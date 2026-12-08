export class RequestBodyError extends Error {
  constructor(statusCode, message) {
    super(message);
    this.name = 'RequestBodyError';
    this.statusCode = statusCode;
  }
}

export async function readJsonBody(req, maxBytes = 10_000) {
  if (!Number.isSafeInteger(maxBytes) || maxBytes < 1) {
    throw new TypeError('maxBytes must be a positive safe integer');
  }

  const declaredLength = Number(req.headers?.['content-length']);
  if (Number.isFinite(declaredLength) && declaredLength > maxBytes) {
    throw new RequestBodyError(413, 'request body too large');
  }

  const chunks = [];
  let totalBytes = 0;
  for await (const chunk of req) {
    const bytes = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    totalBytes += bytes.length;
    if (totalBytes > maxBytes) {
      throw new RequestBodyError(413, 'request body too large');
    }
    chunks.push(bytes);
  }

  if (totalBytes === 0) return {};
  try {
    return JSON.parse(Buffer.concat(chunks).toString('utf8'));
  } catch {
    throw new RequestBodyError(400, 'invalid JSON body');
  }
}
