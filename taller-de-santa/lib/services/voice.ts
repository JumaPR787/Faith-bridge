import type { Lang } from "../types";
import type { VoiceProvider, VoiceResult } from "./types";

export class MockVoiceProvider implements VoiceProvider {
  name = "mock";
  async synthesize(): Promise<VoiceResult> {
    return { kind: "browser" };
  }
}

/** Síntesis con ElevenLabs (text-to-speech). Sin probar contra la API real. */
export class ElevenLabsVoiceProvider implements VoiceProvider {
  name = "elevenlabs";
  constructor(
    private apiKey: string,
    private voices: Record<Lang, string>,
  ) {}

  async synthesize({ text, lang }: { text: string; lang: Lang }): Promise<VoiceResult> {
    const voiceId = this.voices[lang];
    if (!voiceId) throw new Error(`Falta ELEVENLABS_VOICE_ID_${lang.toUpperCase()}`);
    const res = await fetch(`https://api.elevenlabs.io/v1/text-to-speech/${voiceId}?output_format=mp3_44100_128`, {
      method: "POST",
      headers: { "xi-api-key": this.apiKey, "content-type": "application/json", accept: "audio/mpeg" },
      body: JSON.stringify({
        text,
        model_id: "eleven_multilingual_v2",
        voice_settings: { stability: 0.45, similarity_boost: 0.8, style: 0.35 },
      }),
    });
    if (!res.ok) throw new Error(`ElevenLabs ${res.status}`);
    return { kind: "audio", audio: await res.arrayBuffer(), mime: "audio/mpeg" };
  }
}
