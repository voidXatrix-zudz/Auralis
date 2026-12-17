import assert from "node:assert/strict";
import { afterEach, before, beforeEach, describe, test } from "node:test";
import { SignJWT, exportJWK, generateKeyPair } from "jose";
import worker from "../src/index.ts";

const ISSUER = "https://clerk.test.example";
const KEY_A = "a".repeat(40);
const KEY_B = "b".repeat(40);

type Row = { user_id: string; provider: string; payload: string; updated_at: number };

class MemoryDb {
  rows: Row[] = [];
  prepare(sql: string) {
    const db = this;
    let args: unknown[] = [];
    const statement = {
      bind(...values: unknown[]) {
        args = values;
        return statement;
      },
      async first() {
        if (sql.startsWith("INSERT INTO connections")) {
          const [userId, provider, payload, now, cutoff] = args as [string, string, string, number, number];
          const existing = db.rows.find((r) => r.user_id === userId && r.provider === provider);
          if (!existing) {
            db.rows.push({ user_id: userId, provider, payload, updated_at: now });
            return { updated_at: now };
          }
          if (existing.updated_at <= cutoff) {
            existing.payload = payload;
            existing.updated_at = now;
            return { updated_at: now };
          }
          return null;
        }
        throw new Error(`unexpected first(): ${sql}`);
      },
      async all() {
        if (sql.startsWith("SELECT provider, payload, updated_at")) {
          return { results: db.rows.filter((r) => r.user_id === args[0]).map(({ provider, payload, updated_at }) => ({ provider, payload, updated_at })) };
        }
        throw new Error(`unexpected all(): ${sql}`);
      },
      async run() {
        if (sql.startsWith("DELETE FROM connections WHERE user_id = ? AND provider = ?")) {
          db.rows = db.rows.filter((r) => !(r.user_id === args[0] && r.provider === args[1]));
        } else if (sql.startsWith("DELETE FROM connections WHERE user_id = ?")) {
          db.rows = db.rows.filter((r) => r.user_id !== args[0]);
        } else if (sql.startsWith("UPDATE connections SET payload")) {
          const [next, userId, provider, previous] = args as string[];
          const row = db.rows.find((r) => r.user_id === userId && r.provider === provider && r.payload === previous);
          if (row) row.payload = next;
        } else {
          throw new Error(`unexpected run(): ${sql}`);
        }
        return {};
      },
    };
    return statement;
  }
}

let signingKey: CryptoKey;
let db: MemoryDb;
const realFetch = globalThis.fetch;

async function token(options: { sub?: string; issuer?: string; iat?: number; exp?: number; azp?: string } = {}): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const iat = options.iat ?? now;
  return new SignJWT(options.azp ? { azp: options.azp } : {})
    .setProtectedHeader({ alg: "RS256", kid: "test-key" })
    .setSubject(options.sub ?? "user_a")
    .setIssuer(options.issuer ?? ISSUER)
    .setIssuedAt(iat)
    .setNotBefore(iat)
    .setExpirationTime(options.exp ?? iat + 60)
    .sign(signingKey);
}

const envelope = (ownerId: string, cookie = "SID=secret-cookie-value") => JSON.stringify({ version: 1, ownerId, data: { cookie } });

function env(overrides: Record<string, unknown> = {}) {
  return { DB: db, CLERK_ISSUER: ISSUER, ENCRYPTION_KEY: KEY_A, ...overrides } as Parameters<typeof worker.fetch>[1];
}

async function call(method: string, path: string, options: { token?: string | null; body?: unknown; headers?: Record<string, string>; env?: Record<string, unknown> } = {}) {
  const headers: Record<string, string> = { ...options.headers };
  if (options.token !== null) headers.authorization = `Bearer ${options.token ?? (await token())}`;
  let body: string | undefined;
  if (options.body !== undefined) {
    body = typeof options.body === "string" ? options.body : JSON.stringify(options.body);
    headers["content-type"] ??= "application/json; charset=utf-8";
  }
  const response = await worker.fetch(new Request(`https://worker.test${path}`, { method, headers, body }), env(options.env));
  return { status: response.status, body: (await response.json()) as Record<string, any> };
}

let publicJwk: Record<string, unknown>;

before(async () => {
  // The Worker caches the JWKS per issuer, so one key pair serves the whole run.
  const pair = await generateKeyPair("RS256", { extractable: true });
  signingKey = pair.privateKey;
  publicJwk = { ...(await exportJWK(pair.publicKey)), kid: "test-key", alg: "RS256", use: "sig" };
});

beforeEach(() => {
  db = new MemoryDb();
  globalThis.fetch = (async (input: Request | string | URL) => {
    const url = String(input instanceof Request ? input.url : input);
    if (url === `${ISSUER}/.well-known/jwks.json`) return new Response(JSON.stringify({ keys: [publicJwk] }), { headers: { "content-type": "application/json" } });
    return new Response("not found", { status: 404 });
  }) as typeof fetch;
});

afterEach(() => {
  globalThis.fetch = realFetch;
});

describe("authentication", () => {
  test("rejects requests without a token", async () => {
    assert.equal((await call("GET", "/connections", { token: null })).status, 401);
  });

  test("rejects garbage, expired, wrong-issuer and stale tokens", async () => {
    const now = Math.floor(Date.now() / 1000);
    assert.equal((await call("GET", "/connections", { token: "not-a-jwt" })).status, 401);
    assert.equal((await call("GET", "/connections", { token: await token({ iat: now - 600, exp: now - 300 }) })).status, 401);
    assert.equal((await call("GET", "/connections", { token: await token({ issuer: "https://evil.example" }) })).status, 401);
    assert.equal((await call("GET", "/connections", { token: await token({ iat: now - 1200, exp: now + 3600 }) })).status, 401, "token older than 10 minutes");
  });

  test("rejects an unsigned token", async () => {
    const header = Buffer.from(JSON.stringify({ alg: "none" })).toString("base64url");
    const claims = Buffer.from(JSON.stringify({ sub: "user_a", iss: ISSUER, exp: Math.floor(Date.now() / 1000) + 60 })).toString("base64url");
    assert.equal((await call("GET", "/connections", { token: `${header}.${claims}.` })).status, 401);
  });

  test("enforces CLERK_AUTHORIZED_PARTIES when set, and lets tokens without azp through", async () => {
    const env = { CLERK_AUTHORIZED_PARTIES: "https://app.example, https://other.example" };
    assert.equal((await call("GET", "/connections", { token: await token({ azp: "https://evil.example" }), env })).status, 401);
    assert.equal((await call("GET", "/connections", { token: await token({ azp: "https://other.example" }), env })).status, 200);
    assert.equal((await call("GET", "/connections", { token: await token(), env })).status, 200);
    assert.equal((await call("GET", "/connections", { token: await token({ azp: "https://anything.example" }) })).status, 200, "not enforced when unset");
  });

  test("refuses any request that carries an Origin header", async () => {
    assert.equal((await call("GET", "/connections", { headers: { origin: "https://evil.example" } })).status, 403);
  });

  test("returns 500 when the encryption key is missing or short", async () => {
    assert.equal((await call("GET", "/connections", { env: { ENCRYPTION_KEY: undefined } })).status, 500);
    assert.equal((await call("GET", "/connections", { env: { ENCRYPTION_KEY: "short" } })).status, 500);
  });
});

describe("connections", () => {
  test("stores encrypted, restores plaintext, scoped to the caller", async () => {
    const payload = envelope("user_a");
    assert.equal((await call("PUT", "/connections/youtube", { body: { payload } })).status, 200);
    assert.ok(!db.rows[0].payload.includes("secret-cookie-value"), "payload must be encrypted at rest");

    const mine = await call("GET", "/connections");
    assert.equal(mine.body.providers.youtube.payload, payload);

    const other = await call("GET", "/connections", { token: await token({ sub: "user_b" }) });
    assert.deepEqual(other.body.providers, {});
  });

  test("ciphertext copied to another user cannot be decrypted", async () => {
    await call("PUT", "/connections/youtube", { body: { payload: envelope("user_a") } });
    db.rows.push({ ...db.rows[0], user_id: "user_b" });
    const stolen = await call("GET", "/connections", { token: await token({ sub: "user_b" }) });
    assert.deepEqual(stolen.body.providers, {});
  });

  test("rejects an envelope that names a different owner or has no cookie", async () => {
    assert.equal((await call("PUT", "/connections/youtube", { body: { payload: envelope("someone_else") } })).status, 400);
    assert.equal((await call("PUT", "/connections/youtube", { body: { payload: envelope("user_a", "  ") } })).status, 400);
    assert.equal((await call("PUT", "/connections/youtube", { body: { payload: "not json" } })).status, 400);
    assert.equal(db.rows.length, 0);
  });

  test("rejects unknown providers, wrong content type and oversized bodies", async () => {
    assert.equal((await call("PUT", "/connections/tiktok", { body: { payload: "x" } })).status, 400);
    assert.equal((await call("PUT", "/connections/spotify", { body: { payload: "x" }, headers: { "content-type": "text/plain" } })).status, 415);
    assert.equal((await call("PUT", "/connections/spotify", { body: { payload: "x".repeat(70_000) } })).status, 413);
  });

  test("rejects an oversized chunked body without content-length", async () => {
    const chunk = new TextEncoder().encode("x".repeat(10_000));
    const stream = new ReadableStream({
      start(controller) {
        for (let i = 0; i < 10; i++) controller.enqueue(chunk);
        controller.close();
      },
    });
    const response = await worker.fetch(
      new Request("https://worker.test/connections/spotify", {
        method: "PUT",
        headers: { authorization: `Bearer ${await token()}`, "content-type": "application/json" },
        body: stream,
        duplex: "half",
      } as RequestInit),
      env(),
    );
    assert.equal(response.status, 413);
  });

  test("a second save inside five seconds is throttled", async () => {
    assert.equal((await call("PUT", "/connections/spotify", { body: { payload: "one" } })).status, 200);
    assert.equal((await call("PUT", "/connections/spotify", { body: { payload: "two" } })).status, 429);
  });

  test("delete removes one provider, account delete removes all", async () => {
    await call("PUT", "/connections/spotify", { body: { payload: "one" } });
    await call("PUT", "/connections/youtube", { body: { payload: envelope("user_a") } });
    await call("DELETE", "/connections/spotify");
    assert.deepEqual(db.rows.map((r) => r.provider), ["youtube"]);
    await call("DELETE", "/account");
    assert.equal(db.rows.length, 0);
  });

  test("responses are never cacheable and carry nosniff", async () => {
    const response = await worker.fetch(new Request("https://worker.test/connections", { headers: { authorization: `Bearer ${await token()}` } }), env());
    assert.equal(response.headers.get("cache-control"), "no-store");
    assert.equal(response.headers.get("x-content-type-options"), "nosniff");
  });
});

describe("key rotation", () => {
  test("old rows keep working with the previous key and are re-encrypted on read", async () => {
    const payload = envelope("user_a");
    await call("PUT", "/connections/youtube", { body: { payload } });
    const before = db.rows[0].payload;

    const withoutPrevious = await call("GET", "/connections", { env: { ENCRYPTION_KEY: KEY_B } });
    assert.deepEqual(withoutPrevious.body.providers, {}, "new key alone cannot read old rows");

    const rotated = await call("GET", "/connections", { env: { ENCRYPTION_KEY: KEY_B, ENCRYPTION_KEY_PREVIOUS: KEY_A } });
    assert.equal(rotated.body.providers.youtube.payload, payload);
    assert.notEqual(db.rows[0].payload, before, "row was re-encrypted");

    const afterwards = await call("GET", "/connections", { env: { ENCRYPTION_KEY: KEY_B } });
    assert.equal(afterwards.body.providers.youtube.payload, payload, "new key alone works once re-encrypted");
  });
});

describe("rate limiting", () => {
  test("a refused IP limit returns 429 before the token is even checked", async () => {
    const refuse = { limit: async () => ({ success: false }) };
    const response = await call("GET", "/connections", { token: null, headers: { "cf-connecting-ip": "203.0.113.9" }, env: { IP_RATE_LIMITER: refuse } });
    assert.equal(response.status, 429);
  });

  test("a refused user limit returns 429 only after the token is verified", async () => {
    const refuse = { limit: async () => ({ success: false }) };
    assert.equal((await call("GET", "/connections", { env: { USER_RATE_LIMITER: refuse } })).status, 429);
    assert.equal((await call("GET", "/connections", { token: "not-a-jwt", env: { USER_RATE_LIMITER: refuse } })).status, 401);
  });

  test("keys the IP limiter by caller address and the user limiter by verified user", async () => {
    const ipKeys: string[] = [];
    const userKeys: string[] = [];
    const ip = { limit: async ({ key }: { key: string }) => (ipKeys.push(key), { success: true }) };
    const user = { limit: async ({ key }: { key: string }) => (userKeys.push(key), { success: true }) };
    await call("GET", "/connections", { env: { IP_RATE_LIMITER: ip, USER_RATE_LIMITER: user }, headers: { "cf-connecting-ip": "203.0.113.9" } });
    assert.deepEqual(ipKeys, ["ip:203.0.113.9"]);
    assert.deepEqual(userKeys, ["user:user_a"]);
  });

  test("skips the IP limit when the address header is missing, instead of sharing one bucket", async () => {
    const ipKeys: string[] = [];
    const ip = { limit: async ({ key }: { key: string }) => (ipKeys.push(key), { success: false }) };
    assert.equal((await call("GET", "/connections", { env: { IP_RATE_LIMITER: ip } })).status, 200);
    assert.deepEqual(ipKeys, []);
  });

  test("fails open when a binding itself errors", async () => {
    const broken = { limit: async () => { throw new Error("binding down"); } };
    assert.equal((await call("GET", "/connections", { env: { IP_RATE_LIMITER: broken, USER_RATE_LIMITER: broken }, headers: { "cf-connecting-ip": "203.0.113.9" } })).status, 200);
  });
});

describe("error handling", () => {
  test("an unexpected failure returns 500 and logs only the error name, never its message", async () => {
    const lines: string[] = [];
    const realLog = console.log;
    console.log = (line: unknown) => { lines.push(String(line)); };
    try {
      const brokenDb = { prepare() { throw new TypeError("secret-cookie-value leaked in message"); } };
      const response = await call("GET", "/connections", { env: { DB: brokenDb } });
      assert.equal(response.status, 500);
    } finally {
      console.log = realLog;
    }
    const entry = lines.map((l) => { try { return JSON.parse(l); } catch { return null; } }).find((e) => e?.event === "unhandled_error");
    assert.deepEqual(entry, { event: "unhandled_error", name: "TypeError" });
    assert.ok(!lines.join("\n").includes("secret-cookie-value"));
  });
});
