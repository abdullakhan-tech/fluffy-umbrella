import test from 'node:test';
import assert from 'node:assert/strict';
import { assertPublicHttpUrl } from './url-policy.js';

test('accepts an HTTPS hostname only when every DNS answer is public', async () => {
  const url = await assertPublicHttpUrl('https://example.com/path', async () => [
    { address: '93.184.216.34', family: 4 }
  ]);
  assert.equal(url, 'https://example.com/path');
});

test('rejects private and mixed public/private DNS answers', async () => {
  await assert.rejects(assertPublicHttpUrl('https://example.com', async () => [
    { address: '93.184.216.34', family: 4 }, { address: '10.0.0.8', family: 4 }
  ]), /public IPv4/);
  await assert.rejects(assertPublicHttpUrl('http://192.168.1.2'), /public IPv4/);
});

test('rejects loopback, link-local, reserved and local hostnames', async () => {
  for (const url of ['http://127.0.0.1', 'http://169.254.10.2', 'http://localhost',
    'http://printer.local', 'http://service.internal', 'http://224.0.0.1']) {
    await assert.rejects(assertPublicHttpUrl(url));
  }
});

test('rejects unsupported schemes, embedded credentials and IPv6', async () => {
  for (const url of ['file:///etc/passwd', 'ftp://example.com', 'https://user:pass@example.com',
    'http://[::1]']) {
    await assert.rejects(assertPublicHttpUrl(url));
  }
});

test('rejects alternate numeric loopback URL forms after URL canonicalization', async () => {
  for (const url of ['http://127.1', 'http://2130706433', 'http://0x7f000001']) {
    await assert.rejects(assertPublicHttpUrl(url), /public IPv4/);
  }
});

test('fails closed when DNS returns no addresses or lookup fails', async () => {
  await assert.rejects(
    assertPublicHttpUrl('https://empty.example', async () => []),
    /public IPv4/
  );
  await assert.rejects(
    assertPublicHttpUrl('https://missing.example', async () => {
      throw new Error('DNS lookup failed');
    }),
    /DNS lookup failed/
  );
});
