import { AnthropicScriptProvider, MockScriptProvider } from "./script";
import { ElevenLabsVoiceProvider, MockVoiceProvider } from "./voice";
import { HeyGenAvatarProvider, MockAvatarProvider } from "./avatar";
import type { AvatarProvider, ScriptProvider, VoiceProvider } from "./types";

/** Selecciona proveedor por variables de entorno. Sin clave => mock. */
export function getScriptProvider(): ScriptProvider {
  const force = process.env.SCRIPT_PROVIDER === "mock";
  const key = process.env.ANTHROPIC_API_KEY;
  if (!force && key) return new AnthropicScriptProvider(key, process.env.SCRIPT_MODEL || "claude-sonnet-5-5");
  return new MockScriptProvider();
}

export function getVoiceProvider(): VoiceProvider {
  const force = process.env.VOICE_PROVIDER === "mock";
  const key = process.env.ELEVENLABS_API_KEY;
  if (!force && key) {
    return new ElevenLabsVoiceProvider(key, {
      es: process.env.ELEVENLABS_VOICE_ID_ES || "",
      en: process.env.ELEVENLABS_VOICE_ID_EN || process.env.ELEVENLABS_VOICE_ID_ES || "",
    });
  }
  return new MockVoiceProvider();
}

export function getAvatarProvider(): AvatarProvider {
  const force = process.env.AVATAR_PROVIDER === "mock";
  const key = process.env.HEYGEN_API_KEY;
  const avatarId = process.env.HEYGEN_AVATAR_ID;
  if (!force && key && avatarId) return new HeyGenAvatarProvider(key, avatarId);
  return new MockAvatarProvider();
}

export function providerSummary() {
  return {
    script: getScriptProvider().name,
    voice: getVoiceProvider().name,
    avatar: getAvatarProvider().name,
  };
}
