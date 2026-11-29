import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

process.env.DATA_DIR = fs.mkdtempSync(path.join(os.tmpdir(), 'zo-'));
const { callTool, TOOLS } = await import('../lib/tools.js');
const { agentStore } = await import('../lib/store.js');
const { llmReady, ask } = await import('../lib/llm.js');
const { firecrawlReady } = await import('../lib/firecrawl.js');
const { firebaseReady } = await import('../lib/firebase.js');

const mk = () => ({
  d: {
    state: { approvals: [], audit: [] },
    save() {},
    draft() {},
    search: async () => [{ title: 't', url: 'https://example.com', snippet: 's' }],
    fetchText: async () => 'sample text content',
    scrape: async () => 'scraped text',
    crawl: async () => ({ crawled: 1 })
  },
  roster: {
    friday: { role: 'Coder', persona: 'Quick coder' },
    omnivex: { role: 'Researcher', persona: 'Deep researcher' },
    jarvis: { role: 'Orchestrator', persona: 'Coordinator' }
  }
});

test('allowlist: agent apna na hone wala tool nahi chala sakta', async () => {
  await assert.rejects(callTool('rio', ['draft_post'], { tool: 'propose_patch', args: {} }, mk()), /allowed nahi/);
});

test('propose_patch sirf approval queue mein jata hai', async () => {
  const c = mk();
  const r = await callTool('friday', ['propose_patch'], { tool: 'propose_patch', args: { title: 'Fix', files: [{ path: 'a.txt', content: 'x' }] } }, c);
  assert.match(r, /manzoori/);
  assert.equal(c.d.state.approvals[0].status, 'pending');
  assert.equal(c.d.state.audit.at(-1).tier, 'consequential');
});

test('secret files block', async () => {
  for (const p of ['.env', 'app/google-services.json', '../x', '/etc/passwd']) {
    await assert.rejects(callTool('friday', ['propose_patch'], { tool: 'propose_patch', args: { title: 't', files: [{ path: p, content: 'x' }] } }, mk()), /blocked/);
  }
});

test('remember sirf us agent ki memory mein likhta hai', async () => {
  await callTool('friday', ['remember'], { tool: 'remember', args: { fact: 'test fact' } }, mk());
  assert.ok(agentStore('friday').memory().facts.includes('test fact'));
  assert.equal(agentStore('jarvis').memory().facts.length, 0);
});

test('teach dusre agent ki memory mein lesson likhta hai', async () => {
  const c = mk();
  await callTool('friday', ['teach'], { tool: 'teach', args: { agent: 'omnivex', lesson: 'Hifazat zaroori hai' } }, c);
  assert.ok(agentStore('omnivex').memory().lessons.includes('Hifazat zaroori hai'));
});

test('firecrawl tools exist and respect permissions', async () => {
  assert.ok(TOOLS.firecrawl_scrape, 'firecrawl_scrape tool exists');
  assert.ok(TOOLS.firecrawl_crawl, 'firecrawl_crawl tool exists');
  assert.ok(TOOLS.firecrawl_search, 'firecrawl_search tool exists');

  // Omnivex can call firecrawl_scrape
  const c = mk();
  const res = await callTool('omnivex', ['firecrawl_scrape'], { tool: 'firecrawl_scrape', args: { url: 'https://example.com' } }, c);
  assert.ok(typeof res === 'string');
});

test('ai engine and offline fallback respond correctly', async () => {
  // Even without external API keys, fallback returns valid JSON structure
  const res = await ask('Boss system prompt', 'Sirf valid JSON do please');
  const parsed = JSON.parse(res);
  assert.ok(parsed.final || parsed.reply);
});

test('firebase status checks do not throw', () => {
  assert.equal(typeof firebaseReady(), 'boolean');
  assert.equal(typeof firecrawlReady(), 'boolean');
});

test('agent LLM accepts native multi-turn conversation history', async () => {
  const { askJson } = await import('../lib/llm.js');
  const result = await askJson('agent system prompt', [
    { role: 'user', content: 'Mera naam kya hai?' },
    { role: 'assistant', content: 'Aap ne abhi naam nahi bataya.' },
    { role: 'user', content: 'Sirf valid JSON do' }
  ], 300);
  assert.ok(result.reply || result.final);
});

test('agent LLM rejects a conversation without a user turn', async () => {
  const { ask } = await import('../lib/llm.js');
  await assert.rejects(
    ask('agent system prompt', [{ role: 'assistant', content: 'hello' }]),
    /user message/
  );
});

test('speech_to_text and text_to_speech tools run correctly', async () => {
  const c = mk();
  assert.ok(TOOLS.speech_to_text, 'speech_to_text exists');
  assert.ok(TOOLS.text_to_speech, 'text_to_speech exists');
  assert.ok(TOOLS.voice_speak, 'voice_speak exists');

  // Jarvis runs speech_to_text
  const sttRes = await callTool('jarvis', ['speech_to_text'], {
    tool: 'speech_to_text',
    args: { audio: 'bW9jayBhdWRpbw==' }
  }, c);
  const sttObj = JSON.parse(sttRes);
  assert.ok(sttObj.provider);

  // Rio runs text_to_speech
  const ttsRes = await callTool('rio', ['text_to_speech'], {
    tool: 'text_to_speech',
    args: { text: 'Aap sab ko salam!' }
  }, c);
  const ttsObj = JSON.parse(ttsRes);
  assert.ok(ttsObj.provider);

  // Rio speaks voice
  const speakRes = await callTool('rio', ['voice_speak'], {
    tool: 'voice_speak',
    args: { text: 'Zaythar AI Office ab bol sakta hai!' }
  }, c);
  assert.match(speakRes, /Awaaz boli gayi/);
});

test('voice ready checks return valid provider information', async () => {
  const { sttReady } = await import('../lib/speech-to-text.js');
  const { ttsReady } = await import('../lib/text-to-speech.js');
  const stt = sttReady();
  const tts = ttsReady();
  assert.equal(typeof stt.ready, 'boolean');
  assert.ok(stt.provider);
  assert.equal(typeof tts.ready, 'boolean');
  assert.ok(tts.provider);
});

test('connector tools (teams, gitlab, fireflies, azure) have safe fallbacks', async () => {
  const c = mk();
  const teamsRes = await callTool('rio', ['teams_message'], {
    tool: 'teams_message',
    args: { text: 'Task completed' }
  }, c);
  assert.match(teamsRes, /Teams/);

  const gitlabRes = await callTool('friday', ['gitlab_read'], {
    tool: 'gitlab_read',
    args: { project: 'my-proj', path: 'src/main.js' }
  }, c);
  assert.ok(typeof gitlabRes === 'string');

  const firefliesRes = await callTool('omnivex', ['fireflies_transcript'], {
    tool: 'fireflies_transcript',
    args: { transcriptId: 'meeting-123' }
  }, c);
  assert.ok(typeof firefliesRes === 'string');

  const azureRes = await callTool('carbon', ['azure_graph_query'], {
    tool: 'azure_graph_query',
    args: { endpoint: 'users' }
  }, c);
  assert.ok(typeof azureRes === 'string');
});
