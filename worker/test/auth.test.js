import { test } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

const TURSO_URL = "https://monika-test-org.turso.io";

// In-memory stand-in for Turso's /v2/pipeline. It answers the same JSON shape.
function fakeTurso() {
  const users = [];
  const sessions = [];
  const norm = (s) => s.replace(/\s+/g, " ").trim();

  function run(sql, args) {
    const q = norm(sql);
    if (q.startsWith("SELECT id FROM users WHERE username")) {
      return users.filter((u) => u.username === args[0]).map((u) => ({ id: u.id }));
    }
    if (q.startsWith("SELECT * FROM users WHERE username")) {
      return users.filter((u) => u.username === args[0]);
    }
    if (q.includes("FROM sessions JOIN users")) {
      const s = sessions.find((x) => x.token_hash === args[0]);
      if (!s) return [];
      const u = users.find((x) => x.id === s.user_id);
      return u ? [{ id: u.id, username: u.username, email: u.email, name: u.name, expires_at: s.expires_at }] : [];
    }
    if (q.startsWith("INSERT INTO users")) {
      users.push({ id: args[0], username: args[1], email: null, name: args[2],
        password_hash: args[3], password_salt: args[4], created_at: args[5] });
      return [];
    }
    if (q.startsWith("INSERT INTO sessions")) {
      sessions.push({ token_hash: args[0], user_id: args[1], expires_at: args[2] });
      return [];
    }
    if (q.startsWith("DELETE FROM sessions")) {
      const i = sessions.findIndex((x) => x.token_hash === args[0]);
      if (i >= 0) sessions.splice(i, 1);
      return [];
    }
    throw new Error("Unhandled SQL in fake Turso: " + q);
  }

  function typed(value) {
    if (value === null || value === undefined) return { type: "null" };
    if (typeof value === "number") return { type: "integer", value: String(value) };
    return { type: "text", value: String(value) };
  }

  async function handle(url, opts) {
    const stmt = JSON.parse(opts.body).requests[0].stmt;
    const args = stmt.args.map((a) => (a.type === "integer" ? Number(a.value) : a.type === "null" ? null : a.value));
    const rows = run(stmt.sql, args);
    const cols = rows.length ? Object.keys(rows[0]).map((name) => ({ name })) : [];
    const values = rows.map((r) => Object.values(r).map(typed));
    return new Response(JSON.stringify({
      baton: null,
      base_url: null,
      results: [
        { type: "ok", response: { type: "execute", result: { cols, rows: values } } },
        { type: "close" },
      ],
    }), { status: 200 });
  }

  return { users, sessions, handle };
}

let current = null;
const originalFetch = globalThis.fetch;
globalThis.fetch = async (url, opts) => {
  if (String(url).startsWith(TURSO_URL)) return current.handle(url, opts);
  return originalFetch(url, opts);
};

function makeEnv(extra = {}) {
  current = fakeTurso();
  return { TURSO_URL, TURSO_AUTH_TOKEN: "test-token", AUTH_REQUIRED: "false", ...extra };
}

function post(path, body, token) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  return new Request(`https://worker.test${path}`, { method: "POST", headers, body: JSON.stringify(body) });
}

function get(path, token) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  return new Request(`https://worker.test${path}`, { method: "GET", headers });
}

test("signup creates a hashed account in Turso and returns a session", async () => {
  const env = makeEnv();
  const res = await worker.fetch(post("/auth/signup", { username: "Kali_01", password: "strongpass1" }), env);
  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(typeof data.token, "string");
  assert.equal(data.user.username, "kali_01");
  assert.equal(data.user.name, "Kali_01");
  assert.notEqual(current.users[0].password_hash, "strongpass1");
  assert.equal(current.sessions.length, 1);
});

test("signup rejects a taken username in any letter case", async () => {
  const env = makeEnv();
  await worker.fetch(post("/auth/signup", { username: "kali", password: "strongpass1" }), env);
  const res = await worker.fetch(post("/auth/signup", { username: "KALI", password: "strongpass1" }), env);
  assert.equal(res.status, 409);
});

test("signup validates username and password length", async () => {
  const env = makeEnv();
  const badName = await worker.fetch(post("/auth/signup", { username: "a b", password: "strongpass1" }), env);
  assert.equal(badName.status, 400);
  const shortPass = await worker.fetch(post("/auth/signup", { username: "kali", password: "short" }), env);
  assert.equal(shortPass.status, 400);
});

test("login accepts the right password and gives the same error for unknown users and wrong passwords", async () => {
  const env = makeEnv();
  await worker.fetch(post("/auth/signup", { username: "kali", password: "strongpass1" }), env);

  const ok = await worker.fetch(post("/auth/login", { username: "Kali", password: "strongpass1" }), env);
  assert.equal(ok.status, 200);
  assert.equal((await ok.json()).user.username, "kali");

  const wrong = await worker.fetch(post("/auth/login", { username: "kali", password: "nope-nope" }), env);
  const unknown = await worker.fetch(post("/auth/login", { username: "ghost", password: "nope-nope" }), env);
  assert.equal(wrong.status, 401);
  assert.equal(unknown.status, 401);
  assert.equal((await wrong.json()).error, (await unknown.json()).error);
});

test("me returns the user for a valid token, and logout ends the session", async () => {
  const env = makeEnv();
  const signed = await (await worker.fetch(post("/auth/signup", { username: "kali", password: "strongpass1" }), env)).json();

  const me = await worker.fetch(get("/auth/me", signed.token), env);
  assert.equal(me.status, 200);
  assert.equal((await me.json()).user.username, "kali");

  const out = await worker.fetch(post("/auth/logout", {}, signed.token), env);
  assert.equal(out.status, 200);

  const after = await worker.fetch(get("/auth/me", signed.token), env);
  assert.equal(after.status, 401);
});

test("when AUTH_REQUIRED is on, AI routes need a session; health stays open", async () => {
  const env = makeEnv({ AUTH_REQUIRED: "true" });
  const denied = await worker.fetch(post("/chat", { message: "hi", history: [] }), env);
  assert.equal(denied.status, 401);

  const health = await worker.fetch(get("/health"), env);
  assert.notEqual(health.status, 401);
});

test("auth reports a clear error when Turso is not configured", async () => {
  const res = await worker.fetch(get("/auth/me"), {});
  assert.equal(res.status, 503);
});

test("google sign-in is removed", async () => {
  const env = makeEnv();
  const res = await worker.fetch(post("/auth/google", { idToken: "x" }), env);
  assert.equal(res.status, 404);
});
