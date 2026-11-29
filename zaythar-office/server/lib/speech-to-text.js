// Speech-to-Text module for Zaythar AI Office
// Supports Google Cloud Speech-to-Text, OpenAI Whisper, Zaythar FastAPI backend proxy, and local fallback.

const GOOGLE_API_KEY = process.env.GOOGLE_CLOUD_API_KEY || process.env.GOOGLE_API_KEY || process.env.GEMINI_API_KEY || '';
const OPENAI_API_KEY = process.env.OPENAI_API_KEY || '';
const BACKEND_API_URL = (process.env.BACKEND_API_URL || '').replace(/\/$/, '');

export function sttReady() {
  if (GOOGLE_API_KEY) return { ready: true, provider: 'google_cloud' };
  if (OPENAI_API_KEY) return { ready: true, provider: 'openai_whisper' };
  if (BACKEND_API_URL) return { ready: true, provider: 'fastapi_backend' };
  return { ready: false, provider: 'offline_fallback' };
}

export async function transcribeAudio({ audio, mimeType = 'audio/webm', languageCode = 'ur-PK' } = {}) {
  if (!audio) throw new Error('audio data required (base64 or buffer)');
  const base64Audio = typeof audio === 'string' ? audio.replace(/^data:audio\/[^;]+;base64,/, '') : Buffer.from(audio).toString('base64');

  // 1. Google Cloud Speech-to-Text API
  if (GOOGLE_API_KEY) {
    try {
      const res = await fetch(`https://speech.googleapis.com/v1/speech:recognize?key=${GOOGLE_API_KEY}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          config: {
            encoding: mimeType.includes('wav') ? 'LINEAR16' : (mimeType.includes('ogg') ? 'OGG_OPUS' : 'WEBM_OPUS'),
            languageCode: languageCode,
            alternativeLanguageCodes: ['en-US', 'ur-IN', 'hi-IN'],
            enableAutomaticPunctuation: true
          },
          audio: { content: base64Audio }
        }),
        signal: AbortSignal.timeout(15000)
      });
      if (res.ok) {
        const data = await res.json();
        const results = data.results || [];
        const text = results.map(r => r.alternatives?.[0]?.transcript || '').join(' ').trim();
        const confidence = results[0]?.alternatives?.[0]?.confidence || 0.9;
        if (text) {
          return { text, language: languageCode, confidence, provider: 'google_cloud' };
        }
      }
    } catch {}
  }

  // 2. OpenAI Whisper API
  if (OPENAI_API_KEY) {
    try {
      const audioBuffer = Buffer.from(base64Audio, 'base64');
      const ext = mimeType.includes('mp3') ? 'mp3' : (mimeType.includes('wav') ? 'wav' : 'webm');
      const boundary = '----WebKitFormBoundary' + Math.random().toString(36).slice(2);
      const parts = [
        `--${boundary}\r\nContent-Disposition: form-data; name="model"\r\n\r\nwhisper-1\r\n`,
        `--${boundary}\r\nContent-Disposition: form-data; name="language"\r\n\r\nur\r\n`,
        `--${boundary}\r\nContent-Disposition: form-data; name="file"; filename="audio.${ext}"\r\nContent-Type: ${mimeType}\r\n\r\n`
      ];
      const payload = Buffer.concat([
        Buffer.from(parts[0] + parts[1] + parts[2], 'utf-8'),
        audioBuffer,
        Buffer.from(`\r\n--${boundary}--\r\n`, 'utf-8')
      ]);

      const res = await fetch('https://api.openai.com/v1/audio/transcriptions', {
        method: 'POST',
        headers: {
          'Authorization': `Bearer ${OPENAI_API_KEY}`,
          'Content-Type': `multipart/form-data; boundary=${boundary}`
        },
        body: payload,
        signal: AbortSignal.timeout(15000)
      });
      if (res.ok) {
        const data = await res.json();
        if (data.text) {
          return { text: data.text.trim(), language: languageCode, confidence: 0.95, provider: 'openai_whisper' };
        }
      }
    } catch {}
  }

  // 3. Zaythar FastAPI backend proxy
  if (BACKEND_API_URL) {
    try {
      const res = await fetch(`${BACKEND_API_URL}/api/v1/voice/transcribe`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ audio_base64: base64Audio, mime_type: mimeType, language: languageCode }),
        signal: AbortSignal.timeout(15000)
      });
      if (res.ok) {
        const data = await res.json();
        const text = data.text || data.transcript || '';
        if (text) {
          return { text: text.trim(), language: data.language || languageCode, confidence: data.confidence || 0.9, provider: 'fastapi_backend' };
        }
      }
    } catch {}
  }

  // 4. Offline / simulated fallback
  return {
    text: '[Audio received: transcription unavailable in offline mode]',
    language: languageCode,
    confidence: 0.0,
    provider: 'offline_fallback'
  };
}
