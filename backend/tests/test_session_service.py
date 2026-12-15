"""Regression tests for atomic, owner-scoped session writes."""
import asyncio

from app.models import ChatMessage, ChatRole
from app.services.session_service import SessionManager


def message(content: str) -> ChatMessage:
    return ChatMessage(role=ChatRole.USER, content=content)


def test_add_message_creates_and_appends_in_one_locked_operation(monkeypatch):
    manager = SessionManager()

    async def unexpected_separate_create(*args, **kwargs):
        raise AssertionError("add_message must not release the lock via get_or_create_session")

    monkeypatch.setattr(manager, "get_or_create_session", unexpected_separate_create)

    async def scenario():
        await manager.add_message("alice", "session-a", message("first"))
        history = await manager.get_history("alice", "session-a")
        assert [item.content for item in history] == ["first"]

    asyncio.run(scenario())


def test_add_message_keeps_only_the_newest_bounded_history():
    manager = SessionManager()
    manager.MAX_MESSAGES_PER_SESSION = 2

    async def scenario():
        for content in ("old", "middle", "new"):
            await manager.add_message("alice", "session-a", message(content))
        history = await manager.get_history("alice", "session-a")
        assert [item.content for item in history] == ["middle", "new"]

    asyncio.run(scenario())


def test_per_user_session_eviction_does_not_evict_another_users_session():
    manager = SessionManager()
    manager.MAX_SESSIONS_PER_USER = 1
    manager.MAX_SESSIONS = 10

    async def scenario():
        await manager.get_or_create_session("alice", "alice-old")
        await manager.get_or_create_session("bob", "bob-kept")
        await manager.add_message("alice", "alice-new", message("private"))
        assert not await manager.session_exists("alice", "alice-old")
        assert await manager.session_exists("alice", "alice-new")
        assert await manager.session_exists("bob", "bob-kept")
        assert await manager.get_history("bob", "bob-kept") == []

    asyncio.run(scenario())


def test_concurrent_same_session_id_keeps_owner_histories_separate():
    manager = SessionManager()

    async def scenario():
        await asyncio.gather(*[
            manager.add_message(
                owner,
                "shared-client-session",
                message(f"{owner}-{index}"),
            )
            for index in range(25)
            for owner in ("alice", "bob")
        ])

        alice_history = await manager.get_history("alice", "shared-client-session")
        bob_history = await manager.get_history("bob", "shared-client-session")
        assert len(alice_history) == 25
        assert len(bob_history) == 25
        assert all(item.content.startswith("alice-") for item in alice_history)
        assert all(item.content.startswith("bob-") for item in bob_history)

    asyncio.run(scenario())
