"""Provider contract tests for OpenAI Responses and Anthropic Messages APIs."""

import httpx
import pytest

from app.config import settings
from app.models import ChatMessage, ChatRole
from app.services.ai_service import AIService, ProviderNotConfiguredError


def make_response(url: str, payload: dict) -> httpx.Response:
    return httpx.Response(200, json=payload, request=httpx.Request("POST", url))


@pytest.mark.asyncio
async def test_openai_astra_uses_responses_api_and_reasoning_effort(monkeypatch):
    service = AIService()
    captured = {}
    url = "https://api.openai.com/v1/responses"

    async def fake_post(request_url, **kwargs):
        captured["url"] = request_url
        captured.update(kwargs)
        return make_response(url, {
            "status": "completed",
            "output_text": "Astra answer",
            "output": [],
        })

    monkeypatch.setattr(settings, "openai_api_key", "test-openai-key")
    monkeypatch.setattr(service, "_post_with_retry", fake_post)
    try:
        result = await service._call_openai(
            messages=[
                ChatMessage(role=ChatRole.SYSTEM, content="Be accurate."),
                ChatMessage(role=ChatRole.USER, content="Explain a database index."),
            ],
            model="gpt-6.2-astra",
            max_tokens=4096,
            reasoning_effort="xhigh",
        )
    finally:
        await service.close()

    assert result.reply == "Astra answer"
    assert result.provider_used == "openai"
    assert captured["url"] == url
    payload = captured["json"]
    assert payload["model"] == "gpt-6.2-astra"
    assert payload["reasoning"] == {"effort": "xhigh"}
    assert payload["store"] is False
    assert payload["max_output_tokens"] >= 25_000
    assert [item["role"] for item in payload["input"]] == ["system", "user"]
    assert "temperature" not in payload


@pytest.mark.asyncio
async def test_claude_opus_uses_messages_api_adaptive_thinking(monkeypatch):
    service = AIService()
    captured = {}
    url = "https://api.anthropic.com/v1/messages"

    async def fake_post(request_url, **kwargs):
        captured["url"] = request_url
        captured.update(kwargs)
        return make_response(url, {
            "content": [
                {"type": "thinking", "thinking": "This must not be exposed."},
                {"type": "text", "text": "Claude answer"},
            ],
            "stop_reason": "end_turn",
        })

    monkeypatch.setattr(settings, "anthropic_api_key", "test-anthropic-key")
    monkeypatch.setattr(service, "_post_with_retry", fake_post)
    try:
        result = await service._call_anthropic(
            messages=[
                ChatMessage(role=ChatRole.SYSTEM, content="Use concise language."),
                ChatMessage(role=ChatRole.USER, content="Review this design."),
            ],
            model="claude-opus-5-5",
            max_tokens=4096,
            reasoning_effort="high",
        )
    finally:
        await service.close()

    assert result.reply == "Claude answer"
    assert "This must not be exposed" not in result.reply
    assert captured["url"] == url
    assert captured["headers"]["x-api-key"] == "test-anthropic-key"
    assert captured["headers"]["anthropic-version"] == "2023-06-01"
    payload = captured["json"]
    assert payload["model"] == "claude-opus-5-5"
    assert payload["thinking"] == {"type": "adaptive"}
    assert payload["output_config"] == {"effort": "high"}
    assert payload["system"] == "Use concise language."
    assert payload["messages"] == [{"role": "user", "content": "Review this design."}]
    assert payload["max_tokens"] >= 25_000


@pytest.mark.asyncio
async def test_explicit_unconfigured_provider_is_not_replaced_by_local_fallback(monkeypatch):
    service = AIService()
    monkeypatch.setattr(settings, "openai_api_key", "")
    monkeypatch.setattr(settings, "anthropic_api_key", "")
    monkeypatch.setattr(settings, "gemini_api_key", "")
    monkeypatch.setattr(settings, "ollama_base_url", "")
    try:
        with pytest.raises(ProviderNotConfiguredError):
            await service.generate_chat_reply(
                messages=[ChatMessage(role=ChatRole.USER, content="Do something useful.")],
                preferred_provider="anthropic",
            )
    finally:
        await service.close()
