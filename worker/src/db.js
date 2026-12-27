// Minimal Turso client over the HTTP pipeline API (no extra packages).
// Needs TURSO_URL (the https:// database URL) and the TURSO_AUTH_TOKEN secret.

export function isDbConfigured(env) {
  return Boolean(env.TURSO_URL && env.TURSO_AUTH_TOKEN);
}

/** Runs one SQL statement and returns its rows as objects. */
export async function dbRows(env, sql, args = []) {
  const base = String(env.TURSO_URL).replace(/\/+$/, "");
  const response = await fetch(`${base}/v2/pipeline`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${env.TURSO_AUTH_TOKEN}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      requests: [
        { type: "execute", stmt: { sql, args: args.map(toArg) } },
        { type: "close" },
      ],
    }),
  });
  if (!response.ok) throw new Error(`Turso request failed (HTTP ${response.status}).`);
  const data = await response.json();
  const result = data?.results?.[0];
  if (!result || result.type !== "ok") {
    throw new Error(result?.error?.message || "Turso query failed.");
  }
  return rowsOf(result.response.result);
}

export async function dbFirst(env, sql, args = []) {
  const rows = await dbRows(env, sql, args);
  return rows[0] ?? null;
}

export async function dbRun(env, sql, args = []) {
  await dbRows(env, sql, args);
}

function toArg(value) {
  if (value === null || value === undefined) return { type: "null" };
  if (typeof value === "number" && Number.isInteger(value)) return { type: "integer", value: String(value) };
  if (typeof value === "number") return { type: "float", value: String(value) };
  return { type: "text", value: String(value) };
}

function cell(c) {
  if (!c || c.type === "null") return null;
  if (c.type === "integer" || c.type === "float") return Number(c.value);
  return c.value;
}

function rowsOf(result) {
  const names = (result?.cols || []).map((col) => col.name);
  return (result?.rows || []).map((row) =>
    Object.fromEntries(names.map((name, i) => [name, cell(row[i])])),
  );
}
