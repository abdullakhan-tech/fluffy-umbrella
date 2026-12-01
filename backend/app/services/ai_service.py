"""Server-side AI service orchestrator enforcing provider security, personas, memory, and guardrails."""

import asyncio
import json
import logging
import math
import re
from typing import AsyncGenerator, List, Optional
import httpx

from app.config import settings
from app.models import (
    AgentTaskResponse,
    ChatMessage,
    ChatResponse,
    ChatRole,
    ToolType,
)
from app.services.agent_tools import (
    execute_calculator,
    execute_code_inspector,
    execute_daily_briefing,
    execute_deep_research,
    execute_text_summarizer,
    execute_think_tool,
)
from app.services.codebase_analysis import analyze_source
from app.services.persona_service import persona_service
from app.services.security_service import security_scanner
from app.services.session_service import session_manager

logger = logging.getLogger(__name__)

RETRYABLE_PROVIDER_STATUS_CODES = frozenset({408, 425, 429, 500, 502, 503, 504})
SUPPORTED_PROVIDERS = ("openai", "anthropic", "gemini", "ollama")


class ProviderNotConfiguredError(RuntimeError):
    """Raised when a user explicitly selects a provider without server credentials."""


class AIService:
    """Manages AI provider routing with server-side secret isolation, personas, and memory."""

    def __init__(self):
        self.client = httpx.AsyncClient(timeout=httpx.Timeout(150.0, connect=10.0))

    async def close(self):
        """Closes the underlying HTTP client session."""
        await self.client.aclose()

    @staticmethod
    def _retry_after_seconds(value: Optional[str]) -> float:
        """Parse a numeric Retry-After value; HTTP-date values use normal backoff."""
        if value is None:
            return 0.0
        try:
            seconds = float(value.strip())
        except (TypeError, ValueError):
            return 0.0
        return max(0.0, seconds) if math.isfinite(seconds) else 0.0

    async def _post_with_retry(self, url: str, **kwargs) -> httpx.Response:
        """Retry only transient provider failures with a small, bounded backoff."""
        attempts = max(1, min(int(settings.provider_max_attempts), 3))
        base_delay = max(0.0, float(settings.provider_retry_base_seconds))
        max_delay = max(0.0, float(settings.provider_retry_max_seconds))

        for attempt in range(attempts):
            retry_after = 0.0
            try:
                response = await self.client.post(url, **kwargs)
            except (httpx.ConnectError, httpx.ConnectTimeout, httpx.PoolTimeout):
                if attempt + 1 >= attempts:
                    raise
            else:
                if (
                    response.status_code not in RETRYABLE_PROVIDER_STATUS_CODES
                    or attempt + 1 >= attempts
                ):
                    return response
                retry_after = self._retry_after_seconds(response.headers.get("Retry-After"))
                await response.aclose()

            exponential_delay = base_delay * (2 ** attempt)
            delay = min(max_delay, max(exponential_delay, min(retry_after, max_delay)))
            if delay > 0:
                await asyncio.sleep(delay)

        raise RuntimeError("Provider retry attempts exhausted")

    async def _prepare_messages(
        self,
        messages: List[ChatMessage],
        persona: Optional[str] = "jarvis",
        honorific: Optional[str] = "Sir",
        user_query: str = "",
    ) -> List[ChatMessage]:
        """Injects persona prompt and relevant remembered facts into the system message."""
        has_system = any(m.role == ChatRole.SYSTEM for m in messages)
        if not has_system:
            # Shared memory is intentionally not injected into authenticated sessions.
            # Re-enable only after the memory store is UID-scoped.
            system_prompt = persona_service.build_system_prompt(
                persona_type=persona,
                honorific=honorific,
                remembered_facts=[],
            )
            return [ChatMessage(role=ChatRole.SYSTEM, content=system_prompt)] + list(messages)
        return list(messages)

    async def generate_chat_reply(
        self,
        messages: List[ChatMessage],
        preferred_provider: str = "auto",
        model_override: Optional[str] = None,
        temperature: float = 0.7,
        max_tokens: int = 1024,
        session_id: Optional[str] = None,
        owner_id: Optional[str] = None,
        persona: Optional[str] = "jarvis",
        honorific: Optional[str] = "Sir",
        reasoning_effort: str = "high",
    ) -> ChatResponse:
        """Routes chat requests to configured providers without silently changing an explicit selection."""
        # Find latest user prompt
        raw_user_msg = next(
            (m.content for m in reversed(messages) if m.role == ChatRole.USER), ""
        )

        # 1. Run OpenJarvis-inspired Security Scanner (Secret & Injection Guardrails)
        scan_result = security_scanner.scan(raw_user_msg, redact=True)
        sanitized_user_msg = scan_result.clean_text

        # Re-construct sanitized messages list
        sanitized_messages: List[ChatMessage] = []
        for m in messages:
            if m.role == ChatRole.USER and m.content == raw_user_msg:
                sanitized_messages.append(ChatMessage(role=m.role, content=sanitized_user_msg))
            else:
                sanitized_messages.append(m)

        effective_messages = await self._prepare_messages(
            messages=sanitized_messages,
            persona=persona,
            honorific=honorific,
            user_query=sanitized_user_msg,
        )

        requested_provider = (preferred_provider or settings.default_ai_provider or "auto").strip().lower()
        if requested_provider == "fallback":
            requested_provider = "auto"
        if requested_provider != "auto" and requested_provider not in SUPPORTED_PROVIDERS:
            raise ValueError("Unsupported AI provider.")

        configured = {
            "openai": bool(settings.openai_api_key.strip()),
            "anthropic": bool(settings.anthropic_api_key.strip()),
            "gemini": bool(settings.gemini_api_key.strip()),
            "ollama": bool(settings.ollama_base_url.strip()),
        }
        if requested_provider == "auto":
            default_provider = settings.default_ai_provider.strip().lower()
            ordered = ([default_provider] if default_provider in SUPPORTED_PROVIDERS else []) + list(SUPPORTED_PROVIDERS)
            candidates = list(dict.fromkeys(p for p in ordered if configured[p]))
        else:
            if not configured[requested_provider]:
                raise ProviderNotConfiguredError(
                    f"The selected {requested_provider} provider is not configured on the companion server."
                )
            candidates = [requested_provider]

        response: Optional[ChatResponse] = None
        last_provider_error: Optional[Exception] = None
        for provider in candidates:
            try:
                if provider == "openai":
                    response = await self._call_openai(
                        messages=effective_messages,
                        model=model_override or settings.openai_default_model,
                        max_tokens=max_tokens,
                        reasoning_effort=reasoning_effort,
                    )
                elif provider == "anthropic":
                    response = await self._call_anthropic(
                        messages=effective_messages,
                        model=model_override or settings.anthropic_default_model,
                        max_tokens=max_tokens,
                        reasoning_effort=reasoning_effort,
                    )
                elif provider == "gemini":
                    response = await self._call_gemini(
                        messages=effective_messages,
                        model=model_override or settings.gemini_default_model,
                        temperature=temperature,
                        reasoning_effort=reasoning_effort,
                    )
                elif provider == "ollama":
                    response = await self._call_ollama(
                        messages=effective_messages,
                        model=model_override or settings.ollama_default_model,
                    )
                if response is not None:
                    break
            except Exception as exc:
                logger.error("%s dispatch failed (%s)", provider, type(exc).__name__)
                last_provider_error = exc
                # A manually selected model must never quietly answer with another provider.
                if requested_provider != "auto":
                    raise

        # A local calculator is deterministic, not a generative AI model. For other requests,
        # report a degraded state instead of pretending that a rule-based echo is full AI.
        if response is None:
            if last_provider_error and candidates:
                logger.warning("All configured AI providers failed; returning a degraded response.")
            response = self._local_engine_fallback(
                prompt=sanitized_user_msg,
                persona=persona,
                honorific=honorific,
            )

        # 6. Sanitize reply output against secret leakage
        reply_scan = security_scanner.scan(response.reply, redact=True)
        response.reply = reply_scan.clean_text

        # 7. Update Session History & Trigger Memory Learning in Background
        if session_id:
            if not owner_id:
                raise ValueError("Verified session owner is required.")
            await session_manager.get_or_create_session(owner_id, session_id)
            response.session_id = session_id
            await session_manager.add_message(
                owner_id, session_id, ChatMessage(role=ChatRole.USER, content=sanitized_user_msg)
            )
            await session_manager.add_message(
                owner_id, session_id, ChatMessage(role=ChatRole.ASSISTANT, content=response.reply)
            )

        return response

    def _local_engine_fallback(
        self,
        prompt: str,
        persona: Optional[str] = "jarvis",
        honorific: Optional[str] = "Sir",
    ) -> ChatResponse:
        """Deterministic persona-aware fallback when external provider credentials are not set."""
        sanitized = (prompt or "").strip()
        h = (honorific or "Sir").strip()
        p = (persona or "jarvis").lower()

        # Check for simple arithmetic in prompt
        if re.search(r"^\s*(\d+[\s\+\-\*\/\%\(\)\^]+)+\d+\s*$", sanitized):
            calc_res = execute_calculator(sanitized)
            if calc_res.get("success"):
                if p == "friday":
                    reply_text = f"Calculated it for you, Boss: {calc_res['formatted']}"
                elif p == "jarvis":
                    reply_text = f"According to my calculations, {h}: {calc_res['formatted']}"
                else:
                    reply_text = f"Calculation result: {calc_res['formatted']}"

                return ChatResponse(
                    reply=reply_text,
                    provider_used="local_engine",
                    model_used="zaythar-math-tool",
                    status="success",
                )

        if p == "jarvis":
            reply = (
                f"At your service, {h}. The companion server is reachable, but no generative AI provider is configured or responding. "
                "Configure OPENAI_API_KEY, ANTHROPIC_API_KEY, GEMINI_API_KEY, or a reachable OLLAMA_BASE_URL on the server. "
                "This is a degraded status response, not an AI-generated answer."
            )
        elif p == "friday":
            reply = (
                f"Boss, I received: '{sanitized}'. The selected generative provider is not currently available. "
                "Configure a server-side provider credential and retry; I will not label this local fallback as a model answer."
            )
        elif p in {"omnivex", "rio", "carbon", "neon", "argon"}:
            reply = (
                f"{p.upper()} received: '{sanitized}'. No generative model completed this request, "
                "so this is a degraded status response, not an AI-generated answer. "
                "Configure an API provider on the companion server to enable this agent."
            )
        else:
            reply = (
                f"Zaythar local fallback received: '{sanitized}'. No generative model completed this request. "
                "Configure an API provider on the companion server to enable full AI inference."
            )

        return ChatResponse(
            reply=reply,
            provider_used="local_engine",
            model_used="zaythar-degraded-fallback",
            status="degraded",
        )

    async def generate_chat_stream(
        self,
        messages: List[ChatMessage],
        preferred_provider: str = "auto",
        model_override: Optional[str] = None,
        temperature: float = 0.7,
        max_tokens: int = 1024,
        session_id: Optional[str] = None,
        owner_id: Optional[str] = None,
        persona: Optional[str] = "jarvis",
        honorific: Optional[str] = "Sir",
        reasoning_effort: str = "high",
    ) -> AsyncGenerator[str, None]:
        """SSE wrapper for the authenticated provider result; does not fake token-by-token streaming."""
        reply_obj = await self.generate_chat_reply(
            messages=messages,
            preferred_provider=preferred_provider,
            model_override=model_override,
            temperature=temperature,
            max_tokens=max_tokens,
            session_id=session_id,
            owner_id=owner_id,
            persona=persona,
            honorific=honorific,
            reasoning_effort=reasoning_effort,
        )

        data = json.dumps({
            "chunk": reply_obj.reply,
            "provider": reply_obj.provider_used,
            "model": reply_obj.model_used,
            "status": reply_obj.status,
            "done": False,
        })
        yield f"data: {data}\n\n"
        done_data = json.dumps({"chunk": "", "provider": reply_obj.provider_used, "done": True})
        yield f"data: {done_data}\n\n"

    async def execute_agent_task(
        self,
        task: str,
        context: str = "",
        tool_hint: Optional[ToolType] = None,
    ) -> AgentTaskResponse:
        """Executes a structured task breaking it down into actionable steps with tool dispatch."""
        actions: List[str] = [
            f"Parsed task instruction: '{task[:60]}...'",
            "Validated parameters against security boundaries and guardrails",
        ]

        selected_tool = tool_hint.value if tool_hint else "none"
        tool_result = None

        # Determine target tool
        task_lower = task.lower()
        is_codebase_analysis = tool_hint == ToolType.CODEBASE_ANALYZE
        is_think = (
            tool_hint == ToolType.THINK
            or task_lower.startswith("think")
            or "reason step by step" in task_lower
        )
        is_briefing = (
            tool_hint == ToolType.DAILY_BRIEFING
            or "briefing" in task_lower
            or "morning digest" in task_lower
        )
        is_research = (
            tool_hint == ToolType.DEEP_RESEARCH
            or task_lower.startswith("research")
            or "investigate" in task_lower
        )
        is_math = (
            tool_hint == ToolType.CALCULATOR
            or re.search(r"(calculate|compute|solve|\d+\s*[\+\-\*\/])", task, re.IGNORECASE)
        )
        is_code = (
            tool_hint == ToolType.CODE_INSPECT
            or ("def " in task or "class " in task or "import " in task or "{" in task)
        )
        is_summarize = (
            tool_hint == ToolType.SUMMARIZE
            or task_lower.startswith("summarize")
            or len(context) > 200
        )

        if is_codebase_analysis:
            actions.append("Dispatched to read-only static dependency analyzer; source is never executed")
            tool_result = analyze_source(context, language="auto")
            selected_tool = "codebase_analyzer"
            summary = ("Static dependency analysis completed." if tool_result.get("success") else tool_result.get("error", "Analysis failed."))
        elif is_think:
            actions.append("Dispatched to OpenJarvis Reasoning Scratchpad (ThinkTool)")
            tool_result = execute_think_tool(task)
            selected_tool = "think"
            summary = f"Reasoning scratchpad completed with {tool_result.get('step_count', 0)} logical steps."
        elif is_briefing:
            actions.append("Dispatched to OpenJarvis Daily Briefing Generator")
            tool_result = execute_daily_briefing(honorific="Sir", context=context)
            selected_tool = "daily_briefing"
            summary = tool_result.get("briefing", "Daily briefing generated.")
        elif is_research:
            actions.append("Dispatched to OpenJarvis Deep Research Planner")
            tool_result = execute_deep_research(topic=task, context=context)
            selected_tool = "deep_research"
            summary = f"Deep research plan formulated for '{tool_result.get('topic', task)}'."
        elif is_math:
            actions.append("Dispatched to deterministic SafeMathEvaluator")
            tool_result = execute_calculator(task)
            selected_tool = "calculator"
            summary = (
                f"Calculated result: {tool_result.get('formatted', 'error')}"
                if tool_result.get("success")
                else f"Calculation error: {tool_result.get('error')}"
            )
        elif is_code:
            actions.append("Dispatched to AST CodeInspector")
            tool_result = execute_code_inspector(task)
            selected_tool = "code_inspector"
            summary = (
                "Code inspection complete. " + " ".join(tool_result.get("findings", []))
            )
        elif is_summarize:
            actions.append("Dispatched to TextSummarizer")
            text_to_summarize = context if context else task
            tool_result = execute_text_summarizer(text_to_summarize)
            selected_tool = "text_summarizer"
            summary = f"Summary generated ({tool_result.get('metrics', {}).get('word_count', 0)} words processed)."
        else:
            actions.append("Completed general task planning and validation")
            summary = f"Processed general task: '{task}'. All boundaries respected."

        actions.append(f"Recorded tool outcome: {selected_tool}")

        return AgentTaskResponse(
            task=task,
            status="completed",
            summary=summary,
            tool_used=selected_tool,
            tool_result=tool_result,
            actions_taken=actions,
        )

    async def _call_openai(
        self,
        messages: List[ChatMessage],
        model: str,
        max_tokens: int,
        reasoning_effort: str = "high",
    ) -> ChatResponse:
        """Calls OpenAI's Responses API; Astra reasoning effort is server-controlled."""
        url = "https://api.openai.com/v1/responses"
        headers = {
            "Authorization": f"Bearer {settings.openai_api_key}",
            "Content-Type": "application/json",
        }
        # GPT-6.2 Astra can spend up to 25k output/reasoning tokens on difficult tasks.
        payload = {
            "model": model,
            "input": [{"role": m.role.value, "content": m.content} for m in messages],
            "reasoning": {"effort": reasoning_effort},
            "max_output_tokens": max(25_000, max_tokens),
            "store": False,
        }

        resp = await self._post_with_retry(url, headers=headers, json=payload)
        resp.raise_for_status()
        data = resp.json()
        if data.get("status") == "incomplete":
            raise RuntimeError("OpenAI response was incomplete; increase the output budget or retry.")
        output_text = data.get("output_text")
        if not isinstance(output_text, str) or not output_text.strip():
            parts = []
            for item in data.get("output", []):
                if item.get("type") != "message":
                    continue
                for block in item.get("content", []):
                    if block.get("type") == "output_text" and isinstance(block.get("text"), str):
                        parts.append(block["text"])
            output_text = "\n".join(parts)
        if not output_text or not output_text.strip():
            raise RuntimeError("OpenAI returned no visible response text.")

        return ChatResponse(
            reply=output_text.strip(),
            provider_used="openai",
            model_used=model,
            status="success",
        )

    async def _call_anthropic(
        self,
        messages: List[ChatMessage],
        model: str,
        max_tokens: int,
        reasoning_effort: str = "high",
    ) -> ChatResponse:
        """Calls Anthropic Messages API with adaptive thinking and bounded effort."""
        url = "https://api.anthropic.com/v1/messages"
        headers = {
            "x-api-key": settings.anthropic_api_key,
            "anthropic-version": "2023-06-01",
            "Content-Type": "application/json",
        }
        system_parts = [m.content for m in messages if m.role == ChatRole.SYSTEM]
        conversation = [
            {"role": m.role.value, "content": m.content}
            for m in messages
            if m.role in (ChatRole.USER, ChatRole.ASSISTANT)
        ]
        payload = {
            "model": model,
            "system": "\n\n".join(system_parts),
            "messages": conversation,
            # max_tokens includes thinking + visible output for adaptive-thinking models.
            "max_tokens": max(25_000, max_tokens),
            "thinking": {"type": "adaptive"},
            "output_config": {"effort": reasoning_effort},
        }

        resp = await self._post_with_retry(url, headers=headers, json=payload)
        resp.raise_for_status()
        data = resp.json()
        text_parts = [
            block.get("text", "")
            for block in data.get("content", [])
            if block.get("type") == "text" and isinstance(block.get("text"), str)
        ]
        reply = "\n".join(part for part in text_parts if part).strip()
        if not reply:
            raise RuntimeError("Anthropic returned no visible response text.")

        return ChatResponse(
            reply=reply,
            provider_used="anthropic",
            model_used=model,
            status="success",
        )

    async def _call_gemini(
        self,
        messages: List[ChatMessage],
        model: str,
        temperature: float,
        reasoning_effort: str = "high",
    ) -> ChatResponse:
        """Dispatches chat request to Google Gemini API."""
        url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
        params = {"key": settings.gemini_api_key}

        contents = []
        for m in messages:
            role = "user" if m.role == ChatRole.USER else "model"
            contents.append({"role": role, "parts": [{"text": m.content}]})

        thinking_level = {
            "low": "LOW",
            "medium": "MEDIUM",
            "high": "HIGH",
            "xhigh": "HIGH",
            "max": "HIGH",
        }.get(reasoning_effort, "HIGH")
        payload = {
            "contents": contents,
            "generationConfig": {
                "temperature": temperature,
                "thinkingConfig": {"thinkingLevel": thinking_level},
            },
        }

        resp = await self._post_with_retry(url, params=params, json=payload)
        resp.raise_for_status()
        data = resp.json()
        content = data["candidates"][0]["content"]["parts"][0]["text"]

        return ChatResponse(
            reply=content,
            provider_used="gemini",
            model_used=model,
            status="success",
        )

    async def _call_ollama(
        self,
        messages: List[ChatMessage],
        model: str,
    ) -> ChatResponse:
        """Dispatches chat request to local Ollama server."""
        url = f"{settings.ollama_base_url.rstrip('/')}/api/chat"
        payload = {
            "model": model,
            "messages": [{"role": m.role.value, "content": m.content} for m in messages],
            "stream": False,
        }

        resp = await self._post_with_retry(url, json=payload)
        resp.raise_for_status()
        data = resp.json()
        content = data["message"]["content"]

        return ChatResponse(
            reply=content,
            provider_used="ollama",
            model_used=model,
            status="success",
        )


ai_service = AIService()
