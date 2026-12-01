"""All seven web/mobile agents must be first-class personas on the server."""
import pytest

from app.models import ChatRequest, PersonaType
from app.services.persona_service import persona_service
from app.services.ai_service import ai_service

AGENTS = ["jarvis", "friday", "zaythar", "omnivex", "rio", "carbon", "neon", "argon"]


@pytest.mark.parametrize("agent", AGENTS)
def test_agent_is_catalogued(agent):
    info = persona_service.get_persona_info(agent)
    assert info is not None
    assert info.id == PersonaType(agent).value or info.id == PersonaType(agent)
    assert info.default_voice


@pytest.mark.parametrize("agent", ["omnivex", "rio", "carbon", "neon", "argon"])
def test_agent_gets_its_own_system_prompt(agent):
    prompt = persona_service.build_system_prompt(agent, "Sir")
    assert agent.upper() in prompt
    assert "J.A.R.V.I.S" not in prompt


def test_listing_returns_every_agent():
    ids = {str(getattr(p.id, "value", p.id)) for p in persona_service.list_personas()}
    assert set(AGENTS) <= ids


@pytest.mark.parametrize("agent", ["omnivex", "rio", "carbon", "neon", "argon"])
def test_degraded_fallback_names_the_agent(agent):
    resp = ai_service._local_engine_fallback("hello", persona=agent, honorific="Sir")
    assert agent.upper() in resp.reply
    assert resp.status == "degraded"


def test_chat_request_accepts_new_agent():
    req = ChatRequest(messages=[{"role": "user", "content": "hi"}], persona="neon")
    assert req.persona == "neon"
