import dns from 'node:dns/promises';
import net from 'node:net';

function isPublicIPv4(ip) {
  if (net.isIP(ip) !== 4) return false;
  const [a, b] = ip.split('.').map(Number);
  return !(a === 0 || a === 10 || a === 127 || a >= 224
    || (a === 100 && b >= 64 && b <= 127)
    || (a === 169 && b === 254)
    || (a === 172 && b >= 16 && b <= 31)
    || (a === 192 && b === 168)
    || (a === 192 && b === 0)
    || (a === 198 && (b === 18 || b === 19))
    || (a === 198 && b === 51)
    || (a === 203 && b === 0));
}

/**
 * Validate a URL before forwarding it to an external scraping service.
 * IPv6 is deliberately rejected until equivalent range checks are maintained.
 * Every DNS answer must be public to prevent mixed public/private DNS responses.
 */
export async function assertPublicHttpUrl(input, lookupAll = dns.lookup) {
  let url;
  try { url = new URL(String(input)); } catch { throw new Error('invalid URL'); }
  if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password)
    throw new Error('only credential-free http/https URLs are allowed');
  const host = url.hostname.toLowerCase().replace(/^\[|\]$/g, '');
  if (!host || host === 'localhost' || host.endsWith('.localhost') || host.endsWith('.local')
      || host.endsWith('.internal') || host.endsWith('.test'))
    throw new Error('non-public host is blocked');
  if (net.isIP(host) === 6) throw new Error('IPv6 targets are not supported');
  const answers = net.isIP(host) === 4 ? [{ address: host, family: 4 }]
    : await lookupAll(host, { all: true, verbatim: true });
  if (!answers.length || answers.some(x => !isPublicIPv4(x.address)))
    throw new Error('target must resolve only to public IPv4 addresses');
  return url.href;
}
