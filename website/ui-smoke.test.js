import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const html = readFileSync(join(root, "website/app.html"), "utf8");
const css = readFileSync(join(root, "website/app.css"), "utf8");
const js = readFileSync(join(root, "website/app.js"), "utf8");

test("workspace loads one relative stylesheet and script", () => {
  assert.match(html, /name="viewport"[^>]*width=device-width/);
  assert.equal(html.split('href="app.css"').length - 1, 1);
  assert.equal(html.split('src="app.js"').length - 1, 1);
  assert.ok(!html.includes('href="/app.css"'));
  assert.ok(!html.includes('src="/app.js"'));
  assert.ok(html.includes('id="workspaceContent"'));
});

test("every visible navigation view has a renderer and route", () => {
  const views = [...html.matchAll(/data-view="([a-z]+)"/g)].map((match) => match[1]);
  assert.ok(views.length >= 10, "expected the full workspace navigation");
  for (const view of new Set(views)) {
    const renderer = view[0].toUpperCase() + view.slice(1);
    assert.ok(js.includes('case "' + view + '": render' + renderer + 'View(container)'), "missing route for " + view);
    assert.ok(js.includes("function render" + renderer + "View(container)"), "missing renderer for " + view);
  }
});

test("mobile layout has a real off-canvas sidebar", () => {
  assert.ok(css.includes(".app-shell") && css.includes("display: flex;"));
  assert.ok(css.includes("@media (max-width: 768px)"));
  assert.ok(css.includes("position: fixed;") && css.includes(".sidebar.open"));
  assert.ok(js.includes('classList.add("open")'));
  assert.ok(js.includes('classList.remove("open")'));
});

test("projects can be created, persisted, listed and deleted", () => {
  assert.ok(js.includes('readStoredJson("zaythar_projects", [])'));
  assert.ok(js.includes("function renderProjectsView(container)"));
  assert.ok(js.includes("function renderProjectsList()"));
  assert.ok(js.includes("STATE.projects.push("));
  assert.ok(js.includes('localStorage.setItem("zaythar_projects", JSON.stringify(STATE.projects))'));
  assert.ok(js.includes("STATE.projects = STATE.projects.filter"));
});


test("Python runner uses a real Pyodide runtime instead of echoing source text", () => {
  assert.ok(js.includes("loadPyodide"));
  assert.ok(js.includes("runPythonAsync(code)"));
  assert.ok(js.includes("setStdout"));
  assert.ok(!js.includes("Code executed successfully with return code 0."));
});

test("browser workspace does not advertise an unimplemented Firestore sync action", () => {
  assert.ok(js.includes("does not yet have an authenticated Firestore adapter"));
  assert.ok(!js.includes("id=\"syncFirestoreBtn\""));
  assert.ok(!js.includes('$("#syncFirestoreBtn")'));
});

test("untrusted toast and agent response text is inserted safely", () => {
  assert.ok(js.includes("messageNode.textContent = String(message ?? \"\")"));
  assert.ok(js.includes("escapeHtml(res.status)"));
  assert.ok(js.includes("escapeHtml(res.tool_used)"));
  assert.ok(!js.includes("toast.innerHTML ="));
});

test("offline chat clearly reports that no AI response was generated", () => {
  assert.ok(js.includes("no AI response was generated"));
  assert.ok(!js.includes("processing your session via local state"));
});

test("persona and project cards collapse to a single column on mobile", () => {
  assert.ok(css.includes(".personas-grid"));
  assert.ok(css.includes(".projects-grid"));
  assert.match(css, /@media \(max-width: 768px\)[\s\S]*\.personas-grid,[\s\S]*\.projects-grid[\s\S]*grid-template-columns: minmax\(0, 1fr\)/);
});


test("AI provider selection is limited to backend-supported routes and reaches chat requests", () => {
  for (const provider of ["auto", "openai", "gemini", "ollama"]) {
    assert.ok(html.includes('value="' + provider + '"'));
  }
  assert.ok(js.includes("provider: STATE.activeModel"));
  assert.ok(!html.includes('value="pyodide"'));
  assert.ok(!html.includes('value="jarvis"'));
});


test("notification bell opens real diagnostics and supports close and refresh", () => {
  assert.ok(js.includes('$("#notifBellBtn")?.addEventListener("click"'));
  assert.ok(js.includes('$("#closeNotifModalBtn")?.addEventListener("click"'));
  assert.ok(js.includes("Refresh diagnostics"));
  assert.ok(js.includes("backendLastChecked"));
  assert.ok(js.includes("backendLastError"));
});

test("7 Astra AI agents are defined with custom voice profiles and greetings", () => {
  for (const agent of ["jarvis", "friday", "omnivex", "rio", "carbon", "neon", "argon"]) {
    assert.ok(js.includes('id: "' + agent + '"'), "missing agent definition: " + agent);
  }
  assert.ok(js.includes("speakAgentVoice"));
  assert.ok(js.includes("voiceTitle"));
});

test("artifacts view route and sandbox runner exist", () => {
  assert.ok(html.includes('data-view="artifacts"'));
  assert.ok(js.includes('case "artifacts": renderArtifactsView(container)'));
  assert.ok(js.includes("function renderArtifactsView(container)"));
  assert.ok(js.includes("ARTIFACT_PRESETS"));
});

test("topbar contains Astra Agents dock for quick switching", () => {
  assert.ok(html.includes('id="astraAgentsDock"'));
  assert.ok(js.includes("renderAstraAgentsDock"));
  assert.ok(css.includes(".astra-agents-dock"));
});

function extractFunction(name) {
  const start = js.search(new RegExp(`(async )?function ${name}\\(`));
  assert.ok(start >= 0, `missing function ${name}`);
  let depth = 0, i = js.indexOf(") {", start) + 2;
  for (; i < js.length; i++) {
    if (js[i] === "{") depth++;
    else if (js[i] === "}" && --depth === 0) break;
  }
  return js.slice(start, i + 1);
}

test("chat history sent to the backend drops error notices and respects API limits", () => {
  const build = new Function(`${extractFunction("buildChatHistoryPayload")}; return buildChatHistoryPayload;`)();
  const long = "x".repeat(5000);
  const msgs = [
    { role: "user", content: "hello" },
    { role: "assistant", content: "offline notice", error: true },
    { role: "system", content: "nope" },
    { role: "assistant", content: "..." },
    ...Array.from({ length: 30 }, (_, n) => ({ role: n % 2 ? "assistant" : "user", content: n === 29 ? long : `m${n}` }))
  ];
  const out = build(msgs);
  assert.equal(out.length, 20);
  assert.ok(out.every(m => m.role === "user" || m.role === "assistant"));
  assert.ok(!out.some(m => m.content === "offline notice"));
  assert.equal(out.at(-1).content.length, 4000);
});

test("API requests attach the Firebase ID token and explain 401 as sign-in required", async () => {
  const calls = [];
  const factory = new Function("STATE", "AUTH", "fetch", "console",
    `${extractFunction("getAuthToken")}; ${extractFunction("apiRequest")}; return apiRequest;`);
  const AUTH = { user: { getIdToken: async () => "tok123" } };
  let status = 200;
  const fakeFetch = async (url, opts) => { calls.push({ url, opts }); return { status, ok: status < 400, statusText: "x", json: async () => ({ ok: true }) }; };
  const apiRequest = factory({ backendUrl: "http://api.test/" }, AUTH, fakeFetch, { warn() {} });
  await apiRequest("/api/v1/chat", { method: "POST" });
  assert.equal(calls[0].url, "http://api.test/api/v1/chat");
  assert.equal(calls[0].opts.headers.Authorization, "Bearer tok123");
  status = 401;
  await assert.rejects(apiRequest("/api/v1/chat"), (err) => err.status === 401 && /Sign-in required/.test(err.message));
});

test("Memory Vault never calls backend routes that do not exist", () => {
  assert.ok(!js.includes("/api/v1/memory/facts"));
});

test("AI Agents are reachable from the sidebar and an always-visible top bar button", () => {
  assert.ok(html.includes('<span class="nav-text">AI Agents</span>'));
  assert.ok(html.includes('id="agentsQuickBtn"'));
  assert.ok(js.includes('$("#agentsQuickBtn")?.addEventListener("click", () => switchView("personas"))'));
});

test("settings offers Firebase config, Google sign-in and sign-out", () => {
  for (const id of ["firebaseConfigInput", "saveFirebaseConfigBtn", "googleSignInBtn", "signOutBtn", "authStatusText"]) {
    assert.ok(js.includes(`id="${id}"`), `missing ${id}`);
  }
});
