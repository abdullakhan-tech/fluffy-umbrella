"""FastAPI application entrypoint for Zaythar AI Companion Backend with OpenJarvis features."""

from contextlib import asynccontextmanager
import logging
from typing import List

from fastapi import Depends, FastAPI, HTTPException, Path, Request, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse, StreamingResponse

from app.config import settings
from app.models import (
    AgentTaskRequest,
    AgentTaskResponse,
    ChatMessage,
    ChatRequest,
    ChatResponse,
    HealthResponse,
    OrbVisualState,
    PersonaInfo,
    SecurityScanRequest,
    SecurityScanResponse,
    SessionChatRequest,
    SessionSummary,
)
from app.services.ai_service import ProviderNotConfiguredError, ai_service
from app.services.persona_service import persona_service
from app.services.security_service import security_scanner
from app.services.session_service import session_manager
from app.security import AuthenticatedUser, require_authenticated_user

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)
logger = logging.getLogger("zaythar_backend")


@asynccontextmanager
async def lifespan(app: FastAPI):
    logger.info("Starting Zaythar AI Companion Backend v%s (%s)", settings.version, settings.environment)
    yield
    logger.info("Shutting down Zaythar AI Companion Backend")
    await ai_service.close()


app = FastAPI(
    title=settings.app_name,
    version=settings.version,
    description="Python AI Companion Server for Zaythar AI (fluffy-umbrella) with OpenJarvis Core Features",
    lifespan=lifespan,
)

# CORS setup
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origins_list,
    allow_credentials=False,
    allow_methods=["GET", "POST", "DELETE", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type", "X-Firebase-AppCheck"],
)


class RequestSecurityMiddleware:
    """Bound full ASGI request bodies, including chunked requests, and add safe headers."""

    def __init__(self, app, max_bytes: int):
        self.app = app
        self.max_bytes = max_bytes

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return

        response_headers = {
            "X-Content-Type-Options": "nosniff",
            "Referrer-Policy": "no-referrer",
            "Cache-Control": "no-store",
        }
        raw_length = dict(scope.get("headers", [])).get(b"content-length")
        if raw_length:
            try:
                declared_length = int(raw_length)
            except ValueError:
                response = JSONResponse(status_code=400, content={"detail": "Invalid Content-Length header."}, headers=response_headers)
                await response(scope, receive, send)
                return
            if declared_length < 0 or declared_length > self.max_bytes:
                response = JSONResponse(status_code=413, content={"detail": "Request body is too large."}, headers=response_headers)
                await response(scope, receive, send)
                return

        buffered_messages = []
        total_bytes = 0
        while True:
            message = await receive()
            if message["type"] == "http.disconnect":
                return
            if message["type"] != "http.request":
                continue
            total_bytes += len(message.get("body", b""))
            if total_bytes > self.max_bytes:
                response = JSONResponse(status_code=413, content={"detail": "Request body is too large."}, headers=response_headers)
                await response(scope, receive, send)
                return
            buffered_messages.append(message)
            if not message.get("more_body", False):
                break

        async def replay_body():
            if buffered_messages:
                return buffered_messages.pop(0)
            return await receive()

        async def send_with_security_headers(message):
            if message["type"] == "http.response.start":
                headers = list(message.get("headers", []))
                existing = {name.lower() for name, _ in headers}
                for name, value in response_headers.items():
                    encoded_name = name.lower().encode("latin-1")
                    if encoded_name not in existing:
                        headers.append((encoded_name, value.encode("latin-1")))
                message = {**message, "headers": headers}
            await send(message)

        await self.app(scope, replay_body, send_with_security_headers)


app.add_middleware(RequestSecurityMiddleware, max_bytes=settings.max_request_body_bytes)


@app.exception_handler(Exception)
async def generic_exception_handler(request: Request, exc: Exception):
    # Do not log exception messages or tracebacks; provider URLs may contain secrets.
    logger.error("Unhandled request failure (%s)", type(exc).__name__)
    return JSONResponse(
        status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
        content={"detail": "Internal server error."},
    )


@app.get("/", summary="Root index")
async def root():
    return {
        "app": settings.app_name,
        "version": settings.version,
        "status": "online",
        "features": [
            "agent personas (jarvis, friday, zaythar, omnivex, rio, carbon, neon, argon)",
            "owner-scoped authenticated companion sessions",
            "security-guardrails (secret & injection scanner)",
            "agent-tools (think, briefing, research, math, code, summarize)",
            "realtime-sse-streaming",
            "orb-visual-state",
        ],
        "docs_url": "/docs",
    }


@app.get("/health", response_model=HealthResponse, summary="Service health check")
async def health():
    return HealthResponse(
        status="healthy",
        app=settings.app_name,
        version=settings.version,
        environment=settings.environment,
    )




@app.get("/api/v1/models", summary="List configured AI provider routes and their default models")
async def list_models():
    """Expose only provider routes supported by this backend; never advertise unintegrated model brands."""
    providers = [
        {
            "id": "openai",
            "name": "OpenAI",
            "configured": bool(settings.openai_api_key.strip()),
            "default_model": settings.openai_default_model,
            "api": "Responses",
            "reasoning_efforts": ["low", "medium", "high", "xhigh", "max"],
        },
        {
            "id": "anthropic",
            "name": "Anthropic",
            "configured": bool(settings.anthropic_api_key.strip()),
            "default_model": settings.anthropic_default_model,
            "api": "Messages",
            "reasoning_efforts": ["low", "medium", "high", "xhigh", "max"],
        },
        {
            "id": "gemini",
            "name": "Google Gemini",
            "configured": bool(settings.gemini_api_key.strip()),
            "default_model": settings.gemini_default_model,
            "api": "generateContent",
            "reasoning_efforts": ["low", "medium", "high"],
        },
        {
            "id": "ollama",
            "name": "Ollama",
            "configured": bool(settings.ollama_base_url.strip()),
            "default_model": settings.ollama_default_model,
            "api": "chat",
            "reasoning_efforts": [],
        },
    ]
    return {"providers": providers, "selection": "auto", "note": "Model availability depends on server credentials and provider configuration."}

@app.get("/api/v1/status", response_model=HealthResponse, summary="API v1 Status")
async def api_status():
    return HealthResponse(
        status="healthy",
        app=settings.app_name,
        version=settings.version,
        environment=settings.environment,
    )


# ---------------------------------------------------------------------------
# Persona Endpoints (OpenJarvis Core Feature)
# ---------------------------------------------------------------------------

@app.get("/api/v1/personas", response_model=List[PersonaInfo], summary="List available AI personas")
async def list_personas():
    """Returns all available AI agent personas."""
    return persona_service.list_personas()


@app.get("/api/v1/personas/{persona_id}", response_model=PersonaInfo, summary="Get details for a persona")
async def get_persona(persona_id: str):
    """Returns metadata and style characteristics for the requested persona."""
    info = persona_service.get_persona_info(persona_id)
    if not info:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Persona '{persona_id}' not found.")
    return info


# ---------------------------------------------------------------------------
# Global memory endpoints are deliberately disabled until memory storage is UID-scoped.


# Security Guardrails Endpoints (OpenJarvis Core Feature)
# ---------------------------------------------------------------------------

@app.post("/api/v1/security/scan", response_model=SecurityScanResponse, summary="Scan text for secrets and injection")
async def scan_security(
    request: SecurityScanRequest,
    user: AuthenticatedUser = Depends(require_authenticated_user),
):
    """Runs OpenJarvis-inspired secret scanner and prompt injection guardrails."""
    return security_scanner.scan(request.text, redact=request.redact)


# ---------------------------------------------------------------------------
# Chat & Real-Time Streaming Endpoints
# ---------------------------------------------------------------------------

@app.post("/api/v1/chat", response_model=ChatResponse, summary="Authenticated chat completion")
async def chat_completion(
    request: ChatRequest,
    user: AuthenticatedUser = Depends(require_authenticated_user),
):
    try:
        return await ai_service.generate_chat_reply(
            messages=request.messages,
            preferred_provider=request.provider or "auto",
            model_override=request.model,
            temperature=request.temperature,
            max_tokens=request.max_tokens,
            session_id=request.session_id,
            owner_id=user.uid,
            persona=request.persona,
            honorific=request.honorific,
            reasoning_effort=request.reasoning_effort,
        )
    except ProviderNotConfiguredError:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="The selected AI provider is not configured on the companion server.",
        ) from None
    except Exception as exc:
        logger.error("Chat completion failed (%s)", type(exc).__name__)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Chat completion is temporarily unavailable.",
        ) from None


@app.post("/api/v1/chat/stream", summary="Authenticated SSE token streaming")
async def chat_stream(
    request: ChatRequest,
    user: AuthenticatedUser = Depends(require_authenticated_user),
):
    return StreamingResponse(
        ai_service.generate_chat_stream(
            messages=request.messages,
            preferred_provider=request.provider or "auto",
            model_override=request.model,
            temperature=request.temperature,
            max_tokens=request.max_tokens,
            session_id=request.session_id,
            owner_id=user.uid,
            persona=request.persona,
            honorific=request.honorific,
            reasoning_effort=request.reasoning_effort,
        ),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-store", "X-Accel-Buffering": "no"},
    )


@app.get("/api/v1/sessions", response_model=List[SessionSummary], summary="List current user's sessions")
async def list_sessions(user: AuthenticatedUser = Depends(require_authenticated_user)):
    return await session_manager.list_sessions(user.uid)


@app.get("/api/v1/sessions/{session_id}", response_model=List[ChatMessage], summary="Get owned session history")
async def get_session_history(
    session_id: str = Path(..., min_length=1, max_length=100, pattern=r"^[A-Za-z0-9_-]+$"),
    user: AuthenticatedUser = Depends(require_authenticated_user),
):
    if not await session_manager.session_exists(user.uid, session_id):
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found.")
    return await session_manager.get_history(user.uid, session_id)


@app.delete("/api/v1/sessions/{session_id}", summary="Delete an owned session")
async def delete_session(
    session_id: str = Path(..., min_length=1, max_length=100, pattern=r"^[A-Za-z0-9_-]+$"),
    user: AuthenticatedUser = Depends(require_authenticated_user),
):
    deleted = await session_manager.clear_session(user.uid, session_id)
    return {"session_id": session_id, "deleted": deleted}


@app.post("/api/v1/sessions/{session_id}/chat", response_model=ChatResponse, summary="Authenticated session-aware chat")
async def session_chat(
    request: SessionChatRequest,
    session_id: str = Path(..., min_length=1, max_length=100, pattern=r"^[A-Za-z0-9_-]+$"),
    user: AuthenticatedUser = Depends(require_authenticated_user),
):
    from app.models import ChatRole

    await session_manager.get_or_create_session(user.uid, session_id)
    history = await session_manager.get_history(user.uid, session_id)
    full_messages = history + [ChatMessage(role=ChatRole.USER, content=request.message)]
    return await ai_service.generate_chat_reply(
        messages=full_messages,
        preferred_provider=request.provider or "auto",
        model_override=request.model,
        temperature=request.temperature,
        session_id=session_id,
        owner_id=user.uid,
        persona=request.persona,
        honorific=request.honorific,
        reasoning_effort=request.reasoning_effort,
    )


@app.get("/api/v1/orb/animation-state", response_model=OrbVisualState, summary="Public static orb animation hint")
async def orb_visual_state():
    # Never expose process-wide or per-user session counts through a public UI hint.
    return OrbVisualState(
        state="idle",
        pulse_rate_hz=1.2,
        glow_color_hex="#00D2FF",
        active_connections=1,
    )


@app.post("/api/v1/agent/task", response_model=AgentTaskResponse, summary="Authenticated allow-listed agent task")
async def execute_agent_task(
    request: AgentTaskRequest,
    user: AuthenticatedUser = Depends(require_authenticated_user),
):
    """Executes a defined agent task with tool dispatch and returns structured outcome."""
    try:
        response = await ai_service.execute_agent_task(
            task=request.task,
            context=request.context or "",
            tool_hint=request.tool_hint,
        )
        return response
    except Exception as e:
        logger.error("Error in agent task: %s", type(e).__name__)
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Agent task could not be processed.",
        )
