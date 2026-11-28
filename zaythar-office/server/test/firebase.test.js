import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

// Synthetic values prove that credentials alone cannot enable global memory sync.
process.env.FIREBASE_PROJECT_ID = 'synthetic-project';
process.env.FIREBASE_API_KEY = 'synthetic-public-api-key';
process.env.FIREBASE_AUTH_TOKEN = 'synthetic-shared-token';
process.env.DATA_DIR = fs.mkdtempSync(path.join(os.tmpdir(), 'zo-firebase-'));

const { firebaseReady, syncAgentToFirebase, loadAgentFromFirebase } = await import('../lib/firebase.js');
const { agentStore } = await import('../lib/store.js');

test('Firebase memory sync fails closed even when project credentials are configured', async t => {
  const originalFetch = globalThis.fetch;
  let networkCalls = 0;
  globalThis.fetch = async () => {
    networkCalls++;
    throw new Error('Firebase network access must remain disabled');
  };
  t.after(() => { globalThis.fetch = originalFetch; });

  assert.equal(firebaseReady(), false);
  assert.equal(await syncAgentToFirebase('friday', { facts: ['private'] }, null), false);
  assert.equal(await loadAgentFromFirebase('friday'), null);
  assert.equal(networkCalls, 0);
});

test('agent memory remains available in local storage while cloud sync is disabled', () => {
  const store = agentStore('friday');
  store.saveMemory({ facts: ['local-only'], lessons: [], xp: 1 });
  assert.deepEqual(store.memory().facts, ['local-only']);
});
