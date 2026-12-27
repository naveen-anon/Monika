// Accounts and sessions for Moni, stored in Turso.
// Passwords are PBKDF2-SHA256 hashes. Session tokens are random; only their SHA-256
// hash is stored, so a leaked table cannot be used as-is.
import { dbFirst, dbRun, isDbConfigured } from "./db.js";

const PBKDF2_ITERATIONS = 100000;
const SESSION_MS = 30 * 24 * 60 * 60 * 1000;
const USERNAME_PATTERN = /^[a-zA-Z0-9_.]{3,32}$/;
const MIN_PASSWORD_CHARS = 8;
const MAX_PASSWORD_CHARS = 200;
const PROTECTED_PATHS = new Set(["/chat", "/intent", "/tts"]);
const encoder = new TextEncoder();

export async function handleAuth(request, env, path) {
  if (!path.startsWith("/auth/")) return null;
  if (!isDbConfigured(env)) {
    return authError("Accounts are not set up yet.", 503, "service_unavailable");
  }

  const method = request.method;
  if (path === "/auth/signup") return method === "POST" ? signup(request, env) : wrongMethod("POST");
  if (path === "/auth/login") return method === "POST" ? login(request, env) : wrongMethod("POST");
  if (path === "/auth/logout") return method === "POST" ? logout(request, env) : wrongMethod("POST");
  if (path === "/auth/me") return method === "GET" ? me(request, env) : wrongMethod("GET");
  return authError("Not found.", 404, "not_found");
}

/** When AUTH_REQUIRED is "true", AI routes need a valid session. Otherwise nothing changes. */
export async function checkAccess(request, env, path) {
  if (env.AUTH_REQUIRED !== "true" || !PROTECTED_PATHS.has(path)) return null;
  if (!isDbConfigured(env)) {
    return authError("Accounts are not set up yet.", 503, "service_unavailable");
  }
  const user = await currentUser(request, env);
  return user ? null : authError("Please sign in to use Moni.", 401, "unauthorized");
}

export async function currentUser(request, env) {
  if (!isDbConfigured(env)) return null;
  const token = bearerToken(request);
  if (!token) return null;
  const row = await dbFirst(
    env,
    "SELECT users.id, users.username, users.email, users.name, sessions.expires_at FROM sessions JOIN users ON users.id = sessions.user_id WHERE sessions.token_hash = ?",
    [await sha256Hex(token)],
  );
  if (!row || row.expires_at < Date.now()) return null;
  return { id: row.id, username: row.username, email: row.email, name: row.name };
}

async function signup(request, env) {
  const body = await readJson(request);
  const rawName = typeof body?.username === "string" ? body.username.trim() : "";
  const password = typeof body?.password === "string" ? body.password : "";
  const handle = rawName.toLowerCase();

  if (!USERNAME_PATTERN.test(rawName)) {
    return authError("Username must be 3-32 letters, numbers, dots or underscores.", 400, "invalid_username");
  }
  if (password.length < MIN_PASSWORD_CHARS || password.length > MAX_PASSWORD_CHARS) {
    return authError(
      `Password must be ${MIN_PASSWORD_CHARS} to ${MAX_PASSWORD_CHARS} characters.`,
      400,
      "invalid_password",
    );
  }
  const taken = await dbFirst(env, "SELECT id FROM users WHERE username = ?", [handle]);
  if (taken) return authError("That username is taken.", 409, "username_taken");

  const id = crypto.randomUUID();
  const { hash, salt } = await hashPassword(password);
  await dbRun(
    env,
    "INSERT INTO users (id, username, email, name, password_hash, password_salt, created_at) VALUES (?, ?, NULL, ?, ?, ?, ?)",
    [id, handle, rawName, hash, salt, Date.now()],
  );
  return createSession(env, { id, username: handle, email: null, name: rawName });
}

async function login(request, env) {
  const body = await readJson(request);
  const handle = typeof body?.username === "string" ? body.username.trim().toLowerCase() : "";
  const password = typeof body?.password === "string" ? body.password : "";
  const user = handle ? await dbFirst(env, "SELECT * FROM users WHERE username = ?", [handle]) : null;

  // Same answer for an unknown user and a wrong password, so usernames cannot be probed.
  if (!user || !user.password_hash || !user.password_salt) {
    return authError("Wrong username or password.", 401, "invalid_credentials");
  }
  const check = await hashPassword(password, user.password_salt);
  if (!constantTimeEqual(check.hash, user.password_hash)) {
    return authError("Wrong username or password.", 401, "invalid_credentials");
  }
  return createSession(env, { id: user.id, username: user.username, email: user.email, name: user.name });
}

async function me(request, env) {
  const user = await currentUser(request, env);
  return user ? json({ user }) : authError("Please sign in.", 401, "unauthorized");
}

async function logout(request, env) {
  const token = bearerToken(request);
  if (token) {
    await dbRun(env, "DELETE FROM sessions WHERE token_hash = ?", [await sha256Hex(token)]);
  }
  return json({ ok: true });
}

async function createSession(env, user) {
  const token = newToken();
  await dbRun(
    env,
    "INSERT INTO sessions (token_hash, user_id, expires_at) VALUES (?, ?, ?)",
    [await sha256Hex(token), user.id, Date.now() + SESSION_MS],
  );
  return json({
    token,
    user: { id: user.id, username: user.username, email: user.email, name: user.name },
  });
}

async function hashPassword(password, saltBase64 = null) {
  const salt = saltBase64 ? base64ToBytes(saltBase64) : crypto.getRandomValues(new Uint8Array(16));
  const key = await crypto.subtle.importKey("raw", encoder.encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt, iterations: PBKDF2_ITERATIONS, hash: "SHA-256" },
    key,
    256,
  );
  return { hash: bytesToBase64(new Uint8Array(bits)), salt: bytesToBase64(salt) };
}

function newToken() {
  return bytesToBase64(crypto.getRandomValues(new Uint8Array(32)))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

async function sha256Hex(text) {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function bearerToken(request) {
  const match = (request.headers.get("Authorization") || "").match(/^Bearer\s+(\S+)$/i);
  return match ? match[1] : null;
}

function bytesToBase64(bytes) {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary);
}

function base64ToBytes(value) {
  const binary = atob(value);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) out[i] = binary.charCodeAt(i);
  return out;
}

function constantTimeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function readJson(request) {
  try {
    const body = await request.json();
    return body && typeof body === "object" && !Array.isArray(body) ? body : null;
  } catch {
    return null;
  }
}

function json(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
  });
}

function authError(message, status, code) {
  return json({ error: message, code }, status);
}

function wrongMethod(allowed) {
  return new Response(JSON.stringify({ error: "Method not allowed.", code: "method_not_allowed" }), {
    status: 405,
    headers: { "Content-Type": "application/json; charset=utf-8", Allow: allowed },
  });
}
