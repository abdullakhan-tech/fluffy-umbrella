from fastapi.testclient import TestClient
import pytest

from app import security
from app.main import app
from app.services.rate_limit import rate_limiter


@pytest.fixture
def client(monkeypatch):
    monkeypatch.setattr(security, "verify_firebase_id_token", lambda token: {"uid": "codebase-test-user"})
    monkeypatch.setattr(security, "verify_app_check_token", lambda token: {"app_id": "test"})
    rate_limiter.reset()
    with TestClient(app) as test_client:
        yield test_client
    rate_limiter.reset()


def auth_headers():
    return {
        "Authorization": "Bearer synthetic-codebase-test-token",
        "X-Firebase-AppCheck": "synthetic-app-check-token",
    }


def test_codebase_analyzer_agent_endpoint_reports_python_dependencies(client):
    response = client.post(
        "/api/v1/agent/task",
        headers=auth_headers(),
        json={
            "task": "Analyze these Python source dependencies",
            "context": "import os\nimport httpx\nfrom app.core import config",
            "tool_hint": "codebase_analyze",
        },
    )
    assert response.status_code == 200
    payload = response.json()
    assert payload["status"] == "completed"
    assert payload["tool_used"] == "codebase_analyzer"
    assert payload["tool_result"]["syntax_valid"] is True
    assert "httpx" in payload["tool_result"]["external_or_project_dependencies"]


def test_codebase_analyzer_rejects_oversized_source_context(client):
    response = client.post(
        "/api/v1/agent/task",
        headers=auth_headers(),
        json={
            "task": "Analyze source",
            "context": "x" * 20_001,
            "tool_hint": "codebase_analyze",
        },
    )
    assert response.status_code == 422
