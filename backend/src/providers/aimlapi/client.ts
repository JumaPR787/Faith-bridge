import OpenAI from "openai";

/**
 * Cliente de AI/ML API (compatible con OpenAI). Solo cambian la URL base y la clave.
 * La clave se lee de AIMLAPI_API_KEY (backend/.env, nunca versionado).
 * Modelos disponibles: GET https://api.aimlapi.com/v1/models — no adivinar ids.
 */
export const AIMLAPI_BASE_URL = "https://api.aimlapi.com/v1";
export const AIMLAPI_DEFAULT_MODEL = "alibaba/qwen3.7-max";

export function createAimlApiClient(apiKey: string | undefined = process.env.AIMLAPI_API_KEY): OpenAI {
  if (!apiKey) throw new Error("AIMLAPI_API_KEY is not set");
  return new OpenAI({ apiKey, baseURL: AIMLAPI_BASE_URL });
}
