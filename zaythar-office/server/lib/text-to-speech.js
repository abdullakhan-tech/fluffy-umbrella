// Text-to-Speech module for Zaythar AI Office
// Supports Google Cloud Text-to-Speech, OpenAI TTS, Zaythar FastAPI backend proxy, and local fallback.

const GOOGLE_API_KEY = process.env.GOOGLE_CLOUD_API_KEY || process.env.GOOGLE_API_KEY || process.env.GEMINI_API_KEY || '';
const OPENAI_API_KEY = process.env.OPENAI_API_KEY || '';
const BACKEND_API_URL = (process.env.BACKEND_API_URL || '').replace(/\/$/, '');

// Agent voice mapping
export const AGENT_VOICES = {
  boss: { google: 'ur-PK-Standard-A', openai: 'onyx', pitch: 0.0, rate: 1.0 },
  jarvis: { google: 'ur-PK-Standard-B', openai: 'alloy', pitch: -1.0, rate: 0.95 },
  friday: { google: 'ur-PK-Standard-C', openai: 'fable', pitch: 1.0, rate: 1.05 },
  omnivex: { google: 'ur-PK-Standard-B', openai: 'echo', pitch: -0.5, rate: 0.98 },
  rio: { google: 'ur-PK-Standard-C', openai: 'nova', pitch: 1.5, rate: 1.1 },
  carbon: { google: 'ur-PK-Standard-A', openai: 'onyx', pitch: -2.0, rate: 0.9 },
  neon: { google: 'ur-PK-Standard-C', openai: 'shimmer', pitch: 1.2, rate: 1.0 },
  argon: { google: 'ur-PK-Standard-B', openai: 'alloy', pitch: -1.2, rate: 1.0 }
};

export function ttsReady() {
  if (GOOGLE_API_KEY) return { ready: true, provider: 'google_cloud' };
  if (OPENAI_API_KEY) return { ready: true, provider: 'openai_tts' };
  if (BACKEND_API_URL) return { ready: true, provider: 'fastapi_backend' };
  return { ready: false, provider: 'offline_fallback' };
}

export async function synthesizeSpeech({ text, voice, languageCode = 'ur-PK', agentName = 'boss', audioEncoding = 'MP3' } = {}) {
  if (!text) throw new Error('text required for speech synthesis');
  const cleanText = String(text).slice(0, 1000);
  const agentProfile = AGENT_VOICES[String(agentName).toLowerCase()] || AGENT_VOICES.boss;

  // 1. Google Cloud Text-to-Speech API
  if (GOOGLE_API_KEY) {
    try {
      const res = await fetch(`https://texttospeech.googleapis.com/v1/text:synthesize?key=${GOOGLE_API_KEY}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          input: { text: cleanText },
          voice: {
            languageCode: languageCode,
            name: voice || agentProfile.google,
            ssmlGender: agentProfile.pitch > 0 ? 'FEMALE' : 'MALE'
          },
          audioConfig: {
            audioEncoding: audioEncoding === 'OGG' ? 'OGG_OPUS' : 'MP3',
            pitch: agentProfile.pitch,
            speakingRate: agentProfile.rate
          }
        }),
        signal: AbortSignal.timeout(15000)
      });
      if (res.ok) {
        const data = await res.json();
        if (data.audioContent) {
          return {
            audioContent: data.audioContent,
            mimeType: audioEncoding === 'OGG' ? 'audio/ogg' : 'audio/mp3',
            provider: 'google_cloud',
            voice: voice || agentProfile.google
          };
        }
      }
    } catch {}
  }

  // 2. OpenAI Text-to-Speech API
  if (OPENAI_API_KEY) {
    try {
      const selectedVoice = voice || agentProfile.openai;
      const res = await fetch('https://api.openai.com/v1/audio/speech', {
        method: 'POST',
        headers: {
          'Authorization': `Bearer ${OPENAI_API_KEY}`,
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          model: 'tts-1',
          input: cleanText,
          voice: selectedVoice,
          response_format: 'mp3'
        }),
        signal: AbortSignal.timeout(15000)
      });
      if (res.ok) {
        const buffer = await res.arrayBuffer();
        return {
          audioContent: Buffer.from(buffer).toString('base64'),
          mimeType: 'audio/mp3',
          provider: 'openai_tts',
          voice: selectedVoice
        };
      }
    } catch {}
  }

  // 3. Zaythar FastAPI backend proxy
  if (BACKEND_API_URL) {
    try {
      const res = await fetch(`${BACKEND_API_URL}/api/v1/voice/synthesize`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          text: cleanText,
          agent: agentName,
          language: languageCode
        }),
        signal: AbortSignal.timeout(15000)
      });
      if (res.ok) {
        const data = await res.json();
        if (data.audio_base64 || data.audioContent) {
          return {
            audioContent: data.audio_base64 || data.audioContent,
            mimeType: data.mime_type || 'audio/mp3',
            provider: 'fastapi_backend',
            voice: data.voice || agentName
          };
        }
      }
    } catch {}
  }

  // 4. Offline / Web Speech API client-side indicator fallback
  return {
    audioContent: '',
    clientFallback: true,
    text: cleanText,
    languageCode,
    provider: 'client_webspeech_fallback',
    voice: agentProfile.google
  };
}
