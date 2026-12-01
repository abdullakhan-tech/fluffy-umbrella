"""Data validation models enforcing input/output boundaries (Rule 5)."""

from datetime import datetime, timezone
from enum import Enum
from typing import Any, Dict, List, Optional
from pydantic import BaseModel, ConfigDict, Field, field_validator, model_validator


class StrictInputModel(BaseModel):
    """Reject unknown request fields so clients cannot smuggle owner or policy data."""

    model_config = ConfigDict(extra="forbid")


class ChatRole(str, Enum):
    SYSTEM = "system"
    USER = "user"
    ASSISTANT = "assistant"


class PersonaType(str, Enum):
    JARVIS = "jarvis"
    FRIDAY = "friday"
    ZAYTHAR = "zaythar"
    OMNIVEX = "omnivex"
    RIO = "rio"
    CARBON = "carbon"
    NEON = "neon"
    ARGON = "argon"


class PersonaInfo(BaseModel):
    id: str = Field(..., description="Unique persona identifier")
    name: str = Field(..., description="Display name")
    description: str = Field(..., description="Persona description")
    honorific: str = Field(default="Sir", description="Default user honorific")
    honorific_default: str = Field(default="Sir", description="Default user honorific")
    tone: Optional[str] = Field(default=None, description="Behavioral tone")
    default_voice: Optional[str] = Field(default=None, description="Voice identifier")
    traits: List[str] = Field(default_factory=list, description="Core behavioral traits")


class ChatMessage(StrictInputModel):
    role: ChatRole = Field(..., description="Role of the sender")
    content: str = Field(..., min_length=1, max_length=4000, description="Message text")
    timestamp: datetime = Field(
        default_factory=lambda: datetime.now(timezone.utc),
        description="UTC timestamp of the message",
    )


class ChatRequest(StrictInputModel):
    messages: List[ChatMessage] = Field(..., min_length=1, max_length=50, description="Conversation history")
    provider: Optional[str] = Field(default="auto", description="Preferred AI provider")
    model: Optional[str] = Field(default=None, max_length=60, pattern=r"^[A-Za-z0-9._:-]+$", description="Specific model override")
    temperature: float = Field(default=0.7, ge=0.0, le=2.0, description="Sampling temperature")
    max_tokens: int = Field(default=4096, ge=1, le=16384, description="Visible response token budget; reasoning models may reserve additional internal tokens")
    reasoning_effort: str = Field(default="high", pattern=r"^(low|medium|high|xhigh|max)$", description="Reasoning depth supported by the selected provider")
    session_id: Optional[str] = Field(default=None, max_length=100, pattern=r"^[A-Za-z0-9_-]+$", description="Optional session identifier for history")
    persona: Optional[str] = Field(default="jarvis", max_length=50, description="Agent persona to adopt (jarvis, friday, zaythar, omnivex, rio, carbon, neon, argon)")
    honorific: Optional[str] = Field(default="Sir", max_length=50, description="User honorific for Jarvis/Friday")

    @field_validator("messages")
    @classmethod
    def reject_client_system_messages(cls, messages: List[ChatMessage]) -> List[ChatMessage]:
        if any(message.role == ChatRole.SYSTEM for message in messages):
            raise ValueError("System messages are reserved for server policy.")
        return messages



class ChatResponse(BaseModel):
    reply: str = Field(..., description="Generated assistant response")
    provider_used: str = Field(..., description="The AI provider that fulfilled the request")
    model_used: str = Field(..., description="The model that produced the reply")
    status: str = Field(default="success", description="Status indicator")
    session_id: Optional[str] = Field(default=None, description="Active session ID if tracked")
    persona_used: Optional[str] = Field(default="jarvis", description="The persona used to format the reply")


class ToolType(str, Enum):
    CALCULATOR = "calculator"
    SUMMARIZE = "summarize"
    CODE_INSPECT = "code_inspect"
    THINK = "think"
    DAILY_BRIEFING = "daily_briefing"
    DEEP_RESEARCH = "deep_research"
    CODEBASE_ANALYZE = "codebase_analyze"
    GENERAL = "general"


class AgentTaskRequest(StrictInputModel):
    task: str = Field(..., min_length=1, max_length=2000, description="Task instruction for the AI agent")
    context: Optional[str] = Field(default="", max_length=20000, description="Optional supporting context; source snippets are analyzed as data and never executed")
    tool_hint: Optional[ToolType] = Field(default=None, description="Explicit tool hint if known")


class AgentTaskResponse(BaseModel):
    task: str = Field(..., description="Original task query")
    status: str = Field(..., description="Execution status")
    summary: str = Field(..., description="Executive summary of the agent outcome")
    tool_used: str = Field(default="none", description="Name of the deterministic tool executed")
    tool_result: Optional[Dict[str, Any]] = Field(default=None, description="Structured tool output data")
    actions_taken: List[str] = Field(default_factory=list, description="Step-by-step actions executed")


class DecisionRequest(BaseModel):
    question: str = Field(..., min_length=5, max_length=2000, description="Decision or problem to evaluate")
    options: List[str] = Field(..., min_length=2, max_length=8, description="Candidate options to compare")
    criteria: List[str] = Field(default_factory=list, max_length=12, description="Optional decision criteria")
    context: Optional[str] = Field(default="", max_length=10000, description="Supporting evidence, treated as untrusted reference data")
    risk_tolerance: str = Field(default="balanced", max_length=30, description="Conservative, balanced, or aggressive")
    language: Optional[str] = Field(default=None, max_length=40, description="Optional response language")


class StudyMode(str, Enum):
    SUMMARY = "summary"
    NOTES = "notes"
    FLASHCARDS = "flashcards"
    MCQ = "mcq"
    QUIZ = "quiz"
    STUDY_GUIDE = "study_guide"


class StudyRequest(BaseModel):
    document_text: str = Field(..., min_length=1, max_length=50000, description="Extracted document text; treated as untrusted source material")
    mode: StudyMode = Field(default=StudyMode.STUDY_GUIDE, description="Study output to generate")
    language: Optional[str] = Field(default=None, max_length=40, description="Optional output language")
    question_count: int = Field(default=10, ge=3, le=25, description="Number of MCQs or quiz questions")
    provider: Optional[str] = Field(default="auto", description="Preferred configured AI provider")
    model: Optional[str] = Field(default=None, max_length=60, description="Optional provider model override")


class SessionSummary(BaseModel):
    session_id: str = Field(..., description="Unique session ID")
    message_count: int = Field(..., description="Number of stored messages")
    created_at: datetime = Field(..., description="Session creation timestamp")
    last_active: datetime = Field(..., description="Last message timestamp")


class SessionChatRequest(StrictInputModel):
    message: str = Field(..., min_length=1, max_length=4000, description="User prompt message")
    provider: Optional[str] = Field(default="auto", description="Preferred AI provider")
    model: Optional[str] = Field(default=None, max_length=60, description="Specific model override")
    temperature: float = Field(default=0.7, ge=0.0, le=2.0, description="Sampling temperature")
    reasoning_effort: str = Field(default="high", pattern=r"^(low|medium|high|xhigh|max)$", description="Reasoning depth supported by the selected provider")
    persona: Optional[str] = Field(default="jarvis", max_length=50, description="Persona to adopt")
    honorific: Optional[str] = Field(default="Sir", max_length=50, description="User honorific")


class OrbVisualState(BaseModel):
    """Animation parameters for client-side Orb UI rendering (Rule 1)."""
    state: str = Field(..., description="Visual animation state: idle, listening, processing, speaking")
    pulse_rate_hz: float = Field(default=1.0, ge=0.1, le=10.0, description="Orb pulse frequency")
    glow_color_hex: str = Field(default="#00D2FF", description="Primary glow hex color for Compose Canvas")
    active_connections: int = Field(default=1, ge=0, description="Current active client connections")


class FactRecord(BaseModel):
    id: str = Field(..., description="Unique fact ID")
    fact: str = Field(..., min_length=1, max_length=400, description="Durable fact text")
    category: str = Field(default="general", max_length=50, description="Fact category: preference, identity, goal, project")
    created_at: datetime = Field(
        default_factory=lambda: datetime.now(timezone.utc),
        description="Fact creation timestamp",
    )
    source_session_id: Optional[str] = Field(default=None, description="Session that produced this fact")


class FactCreateRequest(BaseModel):
    fact: Optional[str] = Field(default=None, min_length=1, max_length=400, description="Fact statement to store")
    content: Optional[str] = Field(default=None, min_length=1, max_length=400, description="Alternative fact statement field")
    category: Optional[str] = Field(default="general", max_length=50, description="Category classification")

    @model_validator(mode="before")
    @classmethod
    def resolve_fact_content(cls, data: Any) -> Any:
        if isinstance(data, dict):
            val = data.get("fact") or data.get("content")
            if not val:
                raise ValueError("Either 'fact' or 'content' must be provided.")
            data["fact"] = val
            data["content"] = val
        return data


class SecurityFinding(BaseModel):
    pattern: str = Field(..., description="Name of the detected pattern")
    threat_level: str = Field(..., description="Severity level: low, medium, high, critical")
    description: str = Field(..., description="Description of the security finding")
    matched_text: Optional[str] = Field(default=None, description="Masked or truncated detected text")


class SecurityScanRequest(StrictInputModel):
    text: str = Field(..., min_length=1, max_length=10000, description="Text to scan for secrets and injections")
    redact: bool = Field(default=True, description="Whether to return redacted safe text")


class SecurityScanResponse(BaseModel):
    is_safe: bool = Field(..., description="True if no high or critical threats found")
    clean_text: str = Field(..., description="Text with secrets/sensitive data redacted")
    findings: List[SecurityFinding] = Field(default_factory=list, description="List of detected security findings")


class HealthResponse(BaseModel):
    status: str = Field(default="healthy")
    app: str
    version: str
    environment: str
    personas_available: List[str] = Field(default_factory=lambda: ["jarvis", "friday", "zaythar", "omnivex", "rio", "carbon", "neon", "argon"])
    memory_facts_count: int = Field(default=0)
