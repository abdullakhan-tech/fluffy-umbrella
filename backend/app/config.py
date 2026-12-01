"""Application configuration and environment settings."""

from typing import List
from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    app_name: str = "Zaythar AI Companion Backend"
    version: str = "1.1.0"
    environment: str = "development"
    host: str = "127.0.0.1"
    port: int = 8000
    cors_origins: str = ""

    # Firebase Admin verifies ID tokens and App Check using ADC / workload identity.
    firebase_project_id: str = ""
    app_check_required: bool = True
    app_check_allowed_app_ids: str = ""

    # Per-process protection only; use a shared atomic quota store before multi-worker deployment.
    rate_limit_user_per_minute: int = 60
    rate_limit_ip_per_minute: int = 120
    max_request_body_bytes: int = 262144

    # Provider configurations (kept server-side only per Rule 2 and Rule 3)
    openai_api_key: str = ""
    openai_default_model: str = "gpt-6.2-astra"
    anthropic_api_key: str = ""
    anthropic_default_model: str = "claude-opus-5-5"
    gemini_api_key: str = ""
    gemini_default_model: str = "gemini-3.8-flash"
    ollama_base_url: str = "http://localhost:11434"
    ollama_default_model: str = "llama3"
    default_ai_provider: str = "auto"

    # Retry only transient provider failures; the initial request counts as an attempt.
    provider_max_attempts: int = Field(default=2, ge=1, le=3)
    provider_retry_base_seconds: float = Field(default=0.25, ge=0.0, le=2.0)
    provider_retry_max_seconds: float = Field(default=2.0, ge=0.0, le=5.0)

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    @property
    def app_check_allowed_app_ids_list(self) -> List[str]:
        return list(dict.fromkeys(
            app_id.strip()
            for app_id in self.app_check_allowed_app_ids.split(",")
            if app_id.strip()
        ))

    @property
    def cors_origins_list(self) -> List[str]:
        return [
            origin.strip()
            for origin in self.cors_origins.split(",")
            if origin.strip() and origin.strip() != "*"
        ]


settings = Settings()
