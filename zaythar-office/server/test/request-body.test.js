import test from 'node:test';
import assert from 'node:assert/strict';
import { readJsonBody, RequestBodyError } from '../lib/request-body.js';

const request = (chunks, headers = {}) => ({
  headers,
  async *[Symbol.asyncIterator]() {
    for (const chunk of chunks) yield chunk;
  }
});

test('accepts valid JSON and an empty body', async () => {
  assert.deepEqual(await readJsonBody(request(['{"ok":true}'])), { ok: true });
  assert.deepEqual(await readJsonBody(request([])), {});
});

test('rejects a declared oversized body before reading it', async () => {
  let read = false;
  const req = {
    headers: { 'content-length': '10001' },
    async *[Symbol.asyncIterator]() { read = true; yield '{}'; }
  };
  await assert.rejects(readJsonBody(req), e => e instanceof RequestBodyError && e.statusCode === 413);
  assert.equal(read, false);
});

test('counts streamed UTF-8 bytes rather than JavaScript characters', async () => {
  await assert.rejects(
    readJsonBody(request(['{"v":"', '😀', '"}']), 10),
    e => e instanceof RequestBodyError && e.statusCode === 413
  );
});

test('rejects malformed JSON with a client error', async () => {
  await assert.rejects(
    readJsonBody(request(['{"unfinished":'])),
    e => e instanceof RequestBodyError && e.statusCode === 400
  );
});

test('rejects invalid size configuration', async () => {
  await assert.rejects(readJsonBody(request([]), 0), TypeError);
});
