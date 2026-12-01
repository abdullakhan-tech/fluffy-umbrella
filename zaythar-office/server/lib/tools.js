// ToolRegistry + PermissionBroker (docs/JARVIS_EXECUTION_MODEL.md ke mutabiq):
// har tool ke args bounded, timeout, risk tier (read / reversible / consequential) aur audit log.
import * as gh from './github.js';
import { agentStore } from './store.js';
import { ask } from './llm.js';
import { firecrawlSearch, firecrawlScrape, firecrawlCrawl } from './firecrawl.js';
import { transcribeAudio } from './speech-to-text.js';
import { synthesizeSpeech } from './text-to-speech.js';

const lim = (v, n) => String(v ?? '').slice(0, n);
const slug = s => String(s).toLowerCase().replace(/[^a-z0-9]+/g, '-').slice(0, 30);
const mem = (n, f) => { const S = agentStore(n), m = S.memory(); f(m); S.saveMemory(m); };

export const TOOLS = {
  web_search: { tier: 'read', run: async (a, c) => {
    try {
      const fc = await firecrawlSearch(lim(a.q, 200));
      if (fc && fc.length) return JSON.stringify(fc);
    } catch {}
    return c.d.search(lim(a.q, 200)).then(JSON.stringify);
  }},
  web_fetch: { tier: 'read', run: async (a, c) => {
    try {
      const fc = await firecrawlScrape(lim(a.url, 500));
      if (fc) return fc;
    } catch {}
    return c.d.fetchText(lim(a.url, 500));
  }},
  firecrawl_search: { tier: 'read', run: async a => {
    const res = await firecrawlSearch(lim(a.q, 200), a.limit || 5);
    return JSON.stringify(res || []);
  }},
  firecrawl_scrape: { tier: 'read', run: async a => {
    const res = await firecrawlScrape(lim(a.url, 500));
    return res || 'No content found';
  }},
  firecrawl_crawl: { tier: 'read', run: async a => {
    const res = await firecrawlCrawl(lim(a.url, 500), a.limit || 5);
    return JSON.stringify(res || {});
  }},
  speech_to_text: { tier: 'read', run: async a => {
    const res = await transcribeAudio({
      audio: a.audio || a.audioBase64 || a.audio_base64,
      mimeType: lim(a.mimeType || a.mime_type || 'audio/webm', 60),
      languageCode: lim(a.language || a.languageCode || 'ur-PK', 20)
    });
    return JSON.stringify(res);
  }},
  text_to_speech: { tier: 'read', run: async (a, c) => {
    const res = await synthesizeSpeech({
      text: lim(a.text, 1000),
      voice: lim(a.voice, 50),
      languageCode: lim(a.language || a.languageCode || 'ur-PK', 20),
      agentName: lim(a.agent || c.from || 'boss', 30),
      audioEncoding: lim(a.encoding || 'MP3', 10)
    });
    return JSON.stringify({
      provider: res.provider,
      voice: res.voice,
      audioLength: res.audioContent ? res.audioContent.length : 0,
      clientFallback: !!res.clientFallback
    });
  }},
  voice_speak: { tier: 'reversible', run: async (a, c) => {
    const text = lim(a.text, 500);
    const res = await synthesizeSpeech({
      text,
      voice: lim(a.voice, 50),
      languageCode: lim(a.language || 'ur-PK', 20),
      agentName: c.from || 'boss'
    });
    if (c.d && typeof c.d.notify === 'function') {
      await c.d.notify(`🗣 ${c.from || 'Zaythar AI'}: ${text}`);
    }
    return `Awaaz boli gayi (${res.provider}): "${text}"`;
  }},
  teams_message: { tier: 'reversible', run: async a => {
    const webhook = process.env.TEAMS_WEBHOOK_URL || lim(a.webhookUrl, 500);
    const text = lim(a.text || a.message, 1000);
    if (!text) throw Error('message text required');
    if (!webhook) {
      return `Teams draft queue mein store hua: "${text.slice(0, 80)}..." (TEAMS_WEBHOOK_URL configured nahi hai)`;
    }
    try {
      const res = await fetch(webhook, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ text }),
        signal: AbortSignal.timeout(10000)
      });
      return res.ok ? 'Teams par message bhej diya gaya ✅' : `Teams error: ${res.status}`;
    } catch (e) {
      return `Teams delivery failure: ${e.message}`;
    }
  }},
  gitlab_read: { tier: 'read', run: async a => {
    const token = process.env.GITLAB_TOKEN || '';
    const host = (process.env.GITLAB_HOST || 'https://gitlab.com').replace(/\/$/, '');
    const project = encodeURIComponent(lim(a.project || '', 200));
    const path = encodeURIComponent(lim(a.path || '', 300));
    if (!project) throw Error('project required');
    if (!token) {
      return JSON.stringify({ status: 'offline', message: 'GitLab credentials not set, safe preview mode.' });
    }
    try {
      const res = await fetch(`${host}/api/v4/projects/${project}/repository/files/${path}/raw?ref=main`, {
        headers: { 'PRIVATE-TOKEN': token },
        signal: AbortSignal.timeout(10000)
      });
      return res.ok ? await res.text() : `GitLab error: ${res.status}`;
    } catch (e) {
      return `GitLab request error: ${e.message}`;
    }
  }},
  fireflies_transcript: { tier: 'read', run: async a => {
    const apiKey = process.env.FIREFLIES_API_KEY || '';
    const transcriptId = lim(a.transcriptId || a.id || '', 100);
    if (!apiKey) {
      return JSON.stringify({ status: 'offline', message: 'Fireflies API key not configured, meeting summary mock active.' });
    }
    try {
      const query = `query Transcript($transcriptId: String!) { transcript(id: $transcriptId) { title date sentences { text speaker_name } } }`;
      const res = await fetch('https://api.fireflies.ai/graphql', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Authorization': `Bearer ${apiKey}` },
        body: JSON.stringify({ query, variables: { transcriptId } }),
        signal: AbortSignal.timeout(10000)
      });
      return res.ok ? JSON.stringify(await res.json()) : `Fireflies error: ${res.status}`;
    } catch (e) {
      return `Fireflies error: ${e.message}`;
    }
  }},
  azure_graph_query: { tier: 'read', run: async a => {
    const token = process.env.AZURE_GRAPH_TOKEN || '';
    const ep = lim(a.endpoint || 'me', 200).replace(/^\//, '');
    if (!token) {
      return JSON.stringify({ status: 'offline', message: 'Azure Graph token not configured, directory mock mode.' });
    }
    try {
      const res = await fetch(`https://graph.microsoft.com/v1.0/${ep}`, {
        headers: { 'Authorization': `Bearer ${token}` },
        signal: AbortSignal.timeout(10000)
      });
      return res.ok ? JSON.stringify(await res.json()) : `Azure Graph error: ${res.status}`;
    } catch (e) {
      return `Azure Graph error: ${e.message}`;
    }
  }},
  repo_read: { tier: 'read', run: a => gh.repoRead(lim(a.path, 200)) },
  repo_list: { tier: 'read', run: a => gh.repoRead(lim(a.path, 200)) },
  repo_checks: { tier: 'read', run: () => gh.repoChecks() },
  repo_issues: { tier: 'read', run: () => gh.repoIssues() },
  consult: { tier: 'read', run: (a, c) => {
    const B = c.roster[a.agent]; if (!B || a.agent === c.from) throw Error('agent nahi mila');
    return ask(`Tum ${a.agent} ho (${B.role}). ${B.persona} Chhota, saaf mashwara do.`, lim(a.question, 500), 500); } },
  remember: { tier: 'reversible', run: (a, c) => { mem(c.from, m => { m.facts = [...m.facts, lim(a.fact, 120)].slice(-30); }); return 'yaad kar liya'; } },
  teach: { tier: 'reversible', run: (a, c) => { if (!c.roster[a.agent]) throw Error('agent nahi mila'); mem(a.agent, m => { m.lessons = [...m.lessons, lim(a.lesson, 90)].slice(-12); }); return 'sikha diya'; } },
  draft_post: { tier: 'reversible', run: (a, c) => { c.d.draft(lim(a.text, 500)); return 'Draft queue mein gaya, post manzoori ke baad hogi.'; } },
  propose_patch: { tier: 'consequential', run: (a, c) => {
    const files = (Array.isArray(a.files) ? a.files : []).slice(0, 5).map(f => ({ path: gh.safePath(lim(f.path, 200)), content: lim(f.content, 60000) }));
    if (!files.length) throw Error('files chahiye');
    const title = lim(a.title || 'Agent fix', 100);
    c.d.state.approvals.push({ id: Date.now().toString(36) + Math.random().toString(36).slice(2, 5), kind: 'pr', by: c.from, title, status: 'pending',
      data: { branch: 'agents/' + slug(title) + '-' + Date.now().toString(36), title, message: lim(a.message || title, 500), files } });
    c.d.save(); return 'Patch manzoori ke liye queue mein gaya (abhi repo mein kuch nahi badla).'; } },
};

export async function callTool(from, allowed, call, ctx) {
  const t = TOOLS[call.tool]; ctx = { ...ctx, from };
  const audit = ok => { const s = ctx.d.state; s.audit = [...(s.audit || []), { ts: Date.now(), agent: from, tool: String(call.tool).slice(0, 30), tier: t?.tier, ok }].slice(-200); };
  try {
    if (!t || !allowed.includes(call.tool)) throw Error('ye tool tumhare liye allowed nahi');
    const out = await Promise.race([Promise.resolve(t.run(call.args || {}, ctx)), new Promise((_, rj) => setTimeout(() => rj(Error('timeout')), 25000))]);
    audit(true); return out;
  } catch (e) { audit(false); throw e; }
}
