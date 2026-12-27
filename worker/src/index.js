import { checkAccess, handleAuth } from "./auth.js";

const GROQ_CHAT_URL = "https://api.groq.com/openai/v1/chat/completions";
const GOOGLE_TTS_URL = "https://texttospeech.googleapis.com/v1/text:synthesize";

const DEFAULT_GROQ_MODEL = "llama-3.1-8b-instant";
const DEFAULT_GOOGLE_TTS_VOICE = "en-IN-Neural2-A";

const MAX_REQUEST_BYTES = 128 * 1024;
const MAX_CHAT_MESSAGE_CHARS = 4_000;
const MAX_HISTORY_ITEMS = 20;
const MAX_HISTORY_CHARS = 20_000;
const MAX_TTS_TEXT_CHARS = 5_000;
const MAX_TTS_RESPONSE_BYTES = 20 * 1024 * 1024;
const CHAT_TIMEOUT_MS = 30_000;
const TTS_TIMEOUT_MS = 60_000;

const SYSTEM_PROMPT = [
  "You are Monika, a female business assistant. Be professional, warm and concise. Reply in the same language the user writes in (Hinglish or English).",
  "Be natural, empathetic, and concise; usually answer in one to three short sentences.",
  "Stay helpful and honest, and never claim that you are human.",
  "If the user writes in Hinglish (a Hindi and English mix), reply in Hinglish too; otherwise reply in their language."
].join(" ");

class HttpError extends Error {
  constructor(status, code, message) {
    super(message);
    this.name = "HttpError";
    this.status = status;
    this.code = code;
  }
}

export default {
  async fetch(request, env = {}) {
    const runtimeEnv = env ?? {};
    const cors = buildCorsPolicy(request, runtimeEnv);

    if (request.method === "OPTIONS") {
      if (!cors.allowed) {
        return finalizeResponse(
          errorResponse("Origin is not allowed.", 403, "origin_not_allowed"),
          cors.headers,
        );
      }
      return new Response(null, { status: 204, headers: cors.headers });
    }

    if (request.headers.has("Origin") && !cors.allowed) {
      return finalizeResponse(
        errorResponse("Origin is not allowed.", 403, "origin_not_allowed"),
        cors.headers,
      );
    }

    try {
      const response = await routeRequest(request, runtimeEnv);
      return finalizeResponse(response, cors.headers);
    } catch (error) {
      if (error instanceof HttpError) {
        return finalizeResponse(
          errorResponse(error.message, error.status, error.code),
          cors.headers,
        );
      }

      // Log only the error type. Provider bodies and credentials must never reach logs.
      console.error("Unexpected Worker error", error?.name ?? "UnknownError");
      return finalizeResponse(
        errorResponse("Internal server error.", 500, "internal_error"),
        cors.headers,
      );
    }
  },
};

async function routeRequest(request, env) {
  const url = new URL(request.url);
  const path = url.pathname;

  const authResponse = await handleAuth(request, env, path);
  if (authResponse) return authResponse;

  const denied = await checkAccess(request, env, path);
  if (denied) return denied;

  if (path === "/health") {
    if (request.method !== "GET") {
      return methodNotAllowed("GET");
    }
    return healthResponse(env);
  }

  if (path === "/chat") {
    if (request.method !== "POST") {
      return methodNotAllowed("POST");
    }
    if (!isAuthorized(request, env)) {
      return errorResponse("Unauthorized.", 401, "unauthorized");
    }
    return handleChat(request, env);
  }

  if (path === "/intent") {
    if (request.method !== "POST") {
      return methodNotAllowed("POST");
    }
    if (!isAuthorized(request, env)) {
      return errorResponse("Unauthorized.", 401, "unauthorized");
    }
    return handleIntent(request, env);
  }

  if (path === "/tts") {
    if (request.method !== "POST") {
      return methodNotAllowed("POST");
    }
    if (!isAuthorized(request, env)) {
      return errorResponse("Unauthorized.", 401, "unauthorized");
    }
    return handleTts(request, env);
  }

  return errorResponse("Not found.", 404, "not_found");
}

function healthResponse(env) {
  return jsonResponse({
    status: "ok",
    configured: {
      groqApiKey: isConfigured(env.GROQ_API_KEY),
      googleTtsApiKey: isConfigured(env.GOOGLE_TTS_API_KEY),
      appSharedSecret: isConfigured(env.APP_SHARED_SECRET),
    },
  });
}

const INTENT_SYSTEM_PROMPT = [
  "You are Moni, the device assistant inside the Monika app.",
  "Decide whether the user wants one of the device actions listed below.",
  "Reply with ONLY one JSON object and no other text, in this exact shape:",
  "{\"action\": \"<action name or null>\", \"args\": {}, \"reply\": \"<short reply>\"}",
  "Use \"action\": null for normal chat or when no action is needed.",
  "Allowed actions and their args:",
  "open_app {\"app\": name}, open_url {\"url\": https link}, search_web {\"query\"}, search_store {\"query\", \"store\": amazon|flipkart|google_shopping}, open_play_store {\"package\": e.g. com.whatsapp}, toggle_torch {\"state\": on|off, optional}, set_volume {\"direction\": up|down, \"level\": 0-100}, set_brightness {\"level\": 0-100}, open_settings_panel {}, search_contacts {\"query\"}, call_contact {\"number\"}, dial_number {\"number\"}, search_photos {\"query\"}, play_music {\"query\"}, answer_call {}, end_call {}, download_apk {\"url\": https .apk link, \"sha256\": optional 64-hex}, install_apk {}.",
  "Reply in the user's language. If the user writes Hinglish, reply in Hinglish.",
  "Never invent an action outside this list. Never put code or shell commands in args.",
].join(" ");

async function handleIntent(request, env) {
  const payload = await readJsonObject(request);
  const { message, history } = validateChatPayload(payload);
  const apiKey = env.GROQ_API_KEY;

  if (!isConfigured(apiKey)) {
    return errorResponse(
      "Chat service is not configured.",
      503,
      "service_unavailable",
    );
  }

  const model = getConfigString(env.GROQ_MODEL, DEFAULT_GROQ_MODEL);
  const requestBody = {
    model,
    messages: [
      { role: "system", content: INTENT_SYSTEM_PROMPT },
      ...history,
      { role: "user", content: message },
    ],
    temperature: 0.2,
    max_tokens: 1024,
    stream: false,
  };

  let upstream;
  try {
    upstream = await fetch(GROQ_CHAT_URL, {
      method: "POST",
      headers: {
        Accept: "application/json",
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(requestBody),
      signal: AbortSignal.timeout(CHAT_TIMEOUT_MS),
    });
  } catch (error) {
    if (isTimeoutError(error)) {
      return errorResponse("Chat service timed out.", 504, "upstream_timeout");
    }
    console.error("Groq intent request failed", error?.name ?? "UnknownError");
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  if (!upstream.ok) {
    console.error("Groq intent request failed", upstream.status);
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  let responseBody;
  try {
    responseBody = await upstream.json();
  } catch {
    console.error("Groq returned an invalid intent response");
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  const content = extractChatReply(responseBody);
  if (!content) {
    console.error("Groq returned an empty intent response");
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  return jsonResponse(toIntentPayload(content));
}

/** Turns model text into { action, args, reply }. Non-JSON text becomes a plain reply. */
function toIntentPayload(content) {
  const text = content
    .trim()
    .replace(/^```(?:json)?\s*/i, "")
    .replace(/\s*```$/, "");
  try {
    const parsed = JSON.parse(text);
    if (isPlainObject(parsed) && typeof parsed.reply === "string") {
      return {
        action: typeof parsed.action === "string" ? parsed.action : null,
        args: isPlainObject(parsed.args) ? parsed.args : {},
        reply: parsed.reply,
      };
    }
  } catch {
    // Not JSON: fall through and return the text as a plain reply.
  }
  return { action: null, args: {}, reply: content.trim() };
}

async function handleChat(request, env) {
  const payload = await readJsonObject(request);
  const { message, history } = validateChatPayload(payload);
  const apiKey = env.GROQ_API_KEY;

  if (!isConfigured(apiKey)) {
    return errorResponse(
      "Chat service is not configured.",
      503,
      "service_unavailable",
    );
  }

  const model = getConfigString(env.GROQ_MODEL, DEFAULT_GROQ_MODEL);
  const requestBody = {
    model,
    messages: [
      { role: "system", content: SYSTEM_PROMPT },
      ...history,
      { role: "user", content: message },
    ],
    temperature: 0.7,
    max_tokens: 1024,
    stream: false,
  };

  let upstream;
  try {
    upstream = await fetch(GROQ_CHAT_URL, {
      method: "POST",
      headers: {
        Accept: "application/json",
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(requestBody),
      signal: AbortSignal.timeout(CHAT_TIMEOUT_MS),
    });
  } catch (error) {
    if (isTimeoutError(error)) {
      return errorResponse(
        "Chat service timed out.",
        504,
        "upstream_timeout",
      );
    }
    console.error("Groq request failed", error?.name ?? "UnknownError");
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  if (!upstream.ok) {
    console.error("Groq request failed", upstream.status);
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  let responseBody;
  try {
    responseBody = await upstream.json();
  } catch {
    console.error("Groq returned an invalid response");
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  const reply = extractChatReply(responseBody);
  if (!reply) {
    console.error("Groq returned an invalid response");
    return errorResponse(
      "Chat service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  return jsonResponse({ reply });
}

async function handleTts(request, env) {
  const payload = await readJsonObject(request);
  const text = validateTtsPayload(payload);
  const apiKey = env.GOOGLE_TTS_API_KEY;

  if (!isConfigured(apiKey)) {
    return errorResponse(
      "Text-to-speech service is not configured.",
      503,
      "service_unavailable",
    );
  }

  const voiceName = getConfigString(
    env.GOOGLE_TTS_VOICE,
    DEFAULT_GOOGLE_TTS_VOICE,
  );
  // "en-IN-Neural2-A" -> "en-IN"
  const languageCode = voiceName.split("-").slice(0, 2).join("-");

  let upstream;
  try {
    upstream = await fetch(GOOGLE_TTS_URL, {
      method: "POST",
      headers: {
        Accept: "application/json",
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      body: JSON.stringify({
        input: { text },
        voice: { languageCode, name: voiceName },
        audioConfig: { audioEncoding: "MP3" },
      }),
      signal: AbortSignal.timeout(TTS_TIMEOUT_MS),
    });
  } catch (error) {
    if (isTimeoutError(error)) {
      return errorResponse(
        "Text-to-speech service timed out.",
        504,
        "upstream_timeout",
      );
    }
    console.error("Google TTS request failed", error?.name ?? "UnknownError");
    return errorResponse(
      "Text-to-speech service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  if (!upstream.ok) {
    console.error("Google TTS request failed", upstream.status);
    return errorResponse(
      "Text-to-speech service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  // Google returns JSON: { "audioContent": "<base64 MP3>" }
  let audio;
  try {
    const bytes = await readResponseBytes(upstream, MAX_TTS_RESPONSE_BYTES);
    const data = JSON.parse(new TextDecoder().decode(bytes));
    audio = decodeBase64(data?.audioContent);
  } catch (error) {
    if (isTimeoutError(error)) {
      return errorResponse(
        "Text-to-speech service timed out.",
        504,
        "upstream_timeout",
      );
    }
    console.error(
      "Google TTS response could not be read",
      error?.name ?? "UnknownError",
    );
    return errorResponse(
      "Text-to-speech service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  if (!audio || audio.byteLength === 0) {
    console.error("Google TTS returned no audio");
    return errorResponse(
      "Text-to-speech service is temporarily unavailable.",
      502,
      "upstream_error",
    );
  }

  return new Response(audio, {
    status: 200,
    headers: {
      "Cache-Control": "no-store",
      "Content-Length": String(audio.byteLength),
      "Content-Type": "audio/mpeg",
    },
  });
}

function decodeBase64(value) {
  if (typeof value !== "string" || value.length === 0) {
    return null;
  }
  try {
    const binary = atob(value);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i += 1) {
      bytes[i] = binary.charCodeAt(i);
    }
    return bytes;
  } catch {
    return null;
  }
}

function validateChatPayload(payload) {
  if (!isPlainObject(payload)) {
    throw new HttpError(
      400,
      "invalid_request",
      "Request body must be a JSON object.",
    );
  }

  if (typeof payload.message !== "string") {
    throw new HttpError(
      400,
      "invalid_request",
      "message must be a non-empty string.",
    );
  }

  const message = payload.message.trim();
  if (!message) {
    throw new HttpError(
      400,
      "invalid_request",
      "message must be a non-empty string.",
    );
  }
  if (message.length > MAX_CHAT_MESSAGE_CHARS) {
    throw new HttpError(
      400,
      "invalid_request",
      `message must be at most ${MAX_CHAT_MESSAGE_CHARS.toLocaleString("en-US")} characters.`,
    );
  }

  const history = [];
  if (payload.history !== undefined) {
    if (!Array.isArray(payload.history)) {
      throw new HttpError(
        400,
        "invalid_request",
        "history must be an array.",
      );
    }
    if (payload.history.length > MAX_HISTORY_ITEMS) {
      throw new HttpError(
        400,
        "invalid_request",
        `history must contain at most ${MAX_HISTORY_ITEMS} messages.`,
      );
    }

    let historyChars = 0;
    for (const item of payload.history) {
      if (!isPlainObject(item)) {
        throw new HttpError(
          400,
          "invalid_request",
          "Each history message must be an object.",
        );
      }
      if (item.role !== "user" && item.role !== "assistant") {
        throw new HttpError(
          400,
          "invalid_request",
          "Each history message must have a user or assistant role.",
        );
      }
      if (typeof item.content !== "string" || !item.content.trim()) {
        throw new HttpError(
          400,
          "invalid_request",
          "Each history message must have non-empty string content.",
        );
      }
      if (item.content.length > MAX_CHAT_MESSAGE_CHARS) {
        throw new HttpError(
          400,
          "invalid_request",
          `Each history message must be at most ${MAX_CHAT_MESSAGE_CHARS.toLocaleString("en-US")} characters.`,
        );
      }

      historyChars += item.content.length;
      if (historyChars > MAX_HISTORY_CHARS) {
        throw new HttpError(
          400,
          "invalid_request",
          `history must contain at most ${MAX_HISTORY_CHARS.toLocaleString("en-US")} total characters.`,
        );
      }
      history.push({ role: item.role, content: item.content });
    }
  }

  return { message, history };
}

function validateTtsPayload(payload) {
  if (!isPlainObject(payload)) {
    throw new HttpError(
      400,
      "invalid_request",
      "Request body must be a JSON object.",
    );
  }
  if (typeof payload.text !== "string" || !payload.text.trim()) {
    throw new HttpError(
      400,
      "invalid_request",
      "text must be a non-empty string.",
    );
  }

  const text = payload.text.trim();
  if (text.length > MAX_TTS_TEXT_CHARS) {
    throw new HttpError(
      400,
      "invalid_request",
      `text must be at most ${MAX_TTS_TEXT_CHARS.toLocaleString("en-US")} characters.`,
    );
  }
  return text;
}

async function readJsonObject(request) {
  const contentType = getConfigString(request.headers.get("content-type"), "");
  if (contentType && !isJsonMediaType(contentType)) {
    throw new HttpError(
      415,
      "unsupported_media_type",
      "Content-Type must be application/json.",
    );
  }

  let text;
  try {
    text = await readRequestText(request, MAX_REQUEST_BYTES);
  } catch (error) {
    if (error instanceof HttpError) {
      throw error;
    }
    throw new HttpError(
      400,
      "invalid_request",
      "Request body must be valid UTF-8 JSON.",
    );
  }

  let payload;
  try {
    payload = JSON.parse(text);
  } catch {
    throw new HttpError(
      400,
      "invalid_request",
      "Request body must be valid JSON.",
    );
  }

  if (!isPlainObject(payload)) {
    throw new HttpError(
      400,
      "invalid_request",
      "Request body must be a JSON object.",
    );
  }
  return payload;
}

async function readRequestText(request, maxBytes) {
  const contentLength = Number(request.headers.get("content-length"));
  if (Number.isFinite(contentLength) && contentLength > maxBytes) {
    throw new HttpError(
      413,
      "payload_too_large",
      "Request body is too large.",
    );
  }

  if (!request.body) {
    return "";
  }

  const reader = request.body.getReader();
  const chunks = [];
  let totalBytes = 0;

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) {
        break;
      }
      if (!value) {
        continue;
      }

      totalBytes += value.byteLength;
      if (totalBytes > maxBytes) {
        try {
          await reader.cancel();
        } catch {
          // The request is already being rejected.
        }
        throw new HttpError(
          413,
          "payload_too_large",
          "Request body is too large.",
        );
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const bytes = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }

  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  } catch {
    throw new HttpError(
      400,
      "invalid_request",
      "Request body must be valid UTF-8 JSON.",
    );
  }
}

async function readResponseBytes(response, maxBytes) {
  const contentLength = Number(response.headers.get("content-length"));
  if (Number.isFinite(contentLength) && contentLength > maxBytes) {
    throw new Error("Upstream response is too large.");
  }

  if (!response.body) {
    const bytes = new Uint8Array(await response.arrayBuffer());
    if (bytes.byteLength > maxBytes) {
      throw new Error("Upstream response is too large.");
    }
    return bytes;
  }

  const reader = response.body.getReader();
  const chunks = [];
  let totalBytes = 0;

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) {
        break;
      }
      if (!value) {
        continue;
      }

      totalBytes += value.byteLength;
      if (totalBytes > maxBytes) {
        try {
          await reader.cancel();
        } catch {
          // The upstream response is already being rejected.
        }
        throw new Error("Upstream response is too large.");
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const bytes = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return bytes;
}

function extractChatReply(payload) {
  if (!isPlainObject(payload) || !Array.isArray(payload.choices)) {
    return null;
  }

  const choice = payload.choices[0];
  if (!isPlainObject(choice)) {
    return null;
  }

  const message = isPlainObject(choice.message) ? choice.message : null;
  let content = message?.content ?? choice.text;

  if (Array.isArray(content)) {
    content = content
      .map((part) => {
        if (typeof part === "string") {
          return part;
        }
        return isPlainObject(part) && typeof part.text === "string"
          ? part.text
          : "";
      })
      .join("");
  }

  if (typeof content !== "string") {
    return null;
  }
  const reply = content.trim();
  return reply || null;
}

function isAuthorized(request, env) {
  const expected = env.APP_SHARED_SECRET;
  if (!isConfigured(expected)) {
    return true;
  }

  const supplied = request.headers.get("x-app-secret") ?? "";
  return constantTimeEqual(supplied, expected);
}

function constantTimeEqual(left, right) {
  let difference = left.length ^ right.length;
  const length = Math.max(left.length, right.length);

  for (let index = 0; index < length; index += 1) {
    const leftCode = index < left.length ? left.charCodeAt(index) : 0;
    const rightCode = index < right.length ? right.charCodeAt(index) : 0;
    difference |= leftCode ^ rightCode;
  }

  return difference === 0;
}

function buildCorsPolicy(request, env) {
  const headers = new Headers({
    "Access-Control-Allow-Headers": "Accept, Content-Type, X-App-Secret",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Max-Age": "86400",
    Vary: "Origin",
  });

  const configuredOrigins = parseAllowedOrigins(env.CORS_ALLOWED_ORIGINS);
  const wildcard = configuredOrigins.length === 0 || configuredOrigins.includes("*");
  const origin = request.headers.get("Origin");
  let allowed = true;

  if (origin) {
    if (wildcard) {
      headers.set("Access-Control-Allow-Origin", "*");
    } else if (configuredOrigins.includes(origin)) {
      headers.set("Access-Control-Allow-Origin", origin);
    } else {
      allowed = false;
    }
  }

  return { allowed, headers };
}

function parseAllowedOrigins(value) {
  if (Array.isArray(value)) {
    return value
      .filter((origin) => typeof origin === "string")
      .map((origin) => origin.trim())
      .filter(Boolean);
  }
  if (typeof value !== "string" || !value.trim()) {
    return [];
  }
  return value
    .split(",")
    .map((origin) => origin.trim())
    .filter(Boolean);
}

function finalizeResponse(response, corsHeaders) {
  const headers = new Headers(response.headers);
  corsHeaders.forEach((value, key) => headers.set(key, value));
  return new Response(response.body, {
    status: response.status,
    statusText: response.statusText,
    headers,
  });
}

function jsonResponse(payload, status = 200, extraHeaders = {}) {
  const headers = new Headers({
    "Cache-Control": "no-store",
    "Content-Type": "application/json; charset=utf-8",
  });
  for (const [key, value] of Object.entries(extraHeaders)) {
    headers.set(key, value);
  }
  return new Response(JSON.stringify(payload), { status, headers });
}

function errorResponse(message, status, code, extraHeaders = {}) {
  return jsonResponse({ error: message, code }, status, extraHeaders);
}

function methodNotAllowed(allowedMethod) {
  return errorResponse("Method not allowed.", 405, "method_not_allowed", {
    Allow: allowedMethod,
  });
}

function isConfigured(value) {
  return typeof value === "string" && value.length > 0;
}

function getConfigString(value, fallback) {
  if (typeof value !== "string" || !value.trim()) {
    return fallback;
  }
  return value.trim();
}

function isJsonMediaType(contentType) {
  const mediaType = contentType.split(";", 1)[0].trim().toLowerCase();
  return mediaType === "application/json" || mediaType.endsWith("+json");
}

function isPlainObject(value) {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

function isTimeoutError(error) {
  return error?.name === "TimeoutError" || error?.name === "AbortError";
}
