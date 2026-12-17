import { createRemoteJWKSet, jwtVerify } from "jose";

interface D1Result<T> {
  results: T[];
}

interface D1Statement {
  bind(...values: unknown[]): D1Statement;
  first<T>(): Promise<T | null>;
  all<T>(): Promise<D1Result<T>>;
  run(): Promise<unknown>;
}

interface D1Database {
  prepare(query: string): D1Statement;
}

interface RateLimiter {
  limit(options: { key: string }): Promise<{ success: boolean }>;
}

interface Env {
  DB: D1Database;
  CLERK_ISSUER: string;
  ENCRYPTION_KEY?: string;
  /** Set only while rotating ENCRYPTION_KEY; rows are re-encrypted with the new key as they are read. */
  ENCRYPTION_KEY_PREVIOUS?: string;
  /** Optional: comma-separated Clerk `azp` origins allowed to call this Worker. */
  CLERK_AUTHORIZED_PARTIES?: string;
  /** Optional Cloudflare rate limit bindings; requests are never throttled when they are not configured. */
  IP_RATE_LIMITER?: RateLimiter;
  USER_RATE_LIMITER?: RateLimiter;
}

interface ConnectionRow {
  provider: string;
  payload: string;
  updated_at: number;
}

const encoder = new TextEncoder();
const decoder = new TextDecoder();
const allowedProviders = new Set(["youtube", "spotify"]);
const hkdfSalt = encoder.encode("auralis-sync-encryption-v1");
const jwksByIssuer = new Map<string, ReturnType<typeof createRemoteJWKSet>>();

const MAX_BODY_BYTES = 66_000;
const MAX_PAYLOAD_BYTES = 65_536;
const MAX_TOKEN_AGE = "10m";
const MIN_KEY_LENGTH = 32;

function arrayBuffer(bytes: Uint8Array): ArrayBuffer {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  return copy.buffer;
}

/** Operational events only. Never pass tokens, cookies, payloads or user ids here. */
function log(event: string, details: Record<string, string | number> = {}): void {
  console.log(JSON.stringify({ event, ...details }));
}

function json(data: unknown, status = 200, extraHeaders: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
      ...extraHeaders,
    },
  });
}

function unauthorized(): Response {
  return json({ error: "unauthorized" }, 401);
}

function tooManyRequests(): Response {
  return json({ error: "rate_limited" }, 429, { "retry-after": "10" });
}

function encodeBase64(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}

function decodeBase64(value: string): Uint8Array {
  const binary = atob(value);
  return Uint8Array.from(binary, (character) => character.charCodeAt(0));
}

function connectionContext(userId: string, provider: string): Uint8Array {
  return encoder.encode(`${userId}:${provider}`);
}

async function encryptionKey(secret: string, userId: string, provider: string): Promise<CryptoKey> {
  const material = await crypto.subtle.importKey("raw", arrayBuffer(encoder.encode(secret)), "HKDF", false, ["deriveKey"]);
  return crypto.subtle.deriveKey(
    { name: "HKDF", hash: "SHA-256", salt: arrayBuffer(hkdfSalt), info: arrayBuffer(connectionContext(userId, provider)) },
    material,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"],
  );
}

async function encrypt(secret: string, userId: string, provider: string, payload: string): Promise<string> {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const key = await encryptionKey(secret, userId, provider);
  const cipher = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv: arrayBuffer(iv), additionalData: arrayBuffer(connectionContext(userId, provider)) },
    key,
    arrayBuffer(encoder.encode(payload)),
  );
  return `${encodeBase64(iv)}.${encodeBase64(new Uint8Array(cipher))}`;
}

async function decrypt(secret: string, userId: string, provider: string, stored: string): Promise<string | null> {
  try {
    const [ivPart, cipherPart, extra] = stored.split(".");
    if (!ivPart || !cipherPart || extra !== undefined) return null;
    const iv = decodeBase64(ivPart);
    if (iv.byteLength !== 12) return null;
    const key = await encryptionKey(secret, userId, provider);
    const plain = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv: arrayBuffer(iv), additionalData: arrayBuffer(connectionContext(userId, provider)) },
      key,
      arrayBuffer(decodeBase64(cipherPart)),
    );
    return decoder.decode(plain);
  } catch {
    return null;
  }
}

/** Tries the current key first, then the previous key while a rotation is in progress. */
async function decryptStored(
  env: Env,
  userId: string,
  provider: string,
  stored: string,
): Promise<{ plain: string; usedPreviousKey: boolean } | null> {
  const current = await decrypt(env.ENCRYPTION_KEY!, userId, provider, stored);
  if (current !== null) return { plain: current, usedPreviousKey: false };
  if (env.ENCRYPTION_KEY_PREVIOUS && env.ENCRYPTION_KEY_PREVIOUS.length >= MIN_KEY_LENGTH) {
    const previous = await decrypt(env.ENCRYPTION_KEY_PREVIOUS, userId, provider, stored);
    if (previous !== null) return { plain: previous, usedPreviousKey: true };
  }
  return null;
}

async function withinRateLimit(limiter: RateLimiter | undefined, key: string): Promise<boolean> {
  if (!limiter) return true;
  try {
    return (await limiter.limit({ key })).success;
  } catch {
    return true;
  }
}

async function authenticate(request: Request, env: Env): Promise<string | null> {
  const authorization = request.headers.get("authorization");
  const match = authorization?.match(/^Bearer ([^\s]+)$/i);
  if (!match || !env.CLERK_ISSUER) return null;

  const issuer = env.CLERK_ISSUER.replace(/\/$/, "");
  let jwks = jwksByIssuer.get(issuer);
  if (!jwks) {
    jwks = createRemoteJWKSet(new URL(".well-known/jwks.json", `${issuer}/`));
    jwksByIssuer.set(issuer, jwks);
  }

  try {
    const { payload } = await jwtVerify(match[1], jwks, {
      algorithms: ["RS256"],
      issuer,
      clockTolerance: 10,
      maxTokenAge: MAX_TOKEN_AGE,
      requiredClaims: ["sub", "exp", "iat", "nbf"],
    });
    if (typeof payload.sub !== "string" || !payload.sub) return null;
    const allowedParties = (env.CLERK_AUTHORIZED_PARTIES ?? "").split(",").map((value) => value.trim()).filter(Boolean);
    if (allowedParties.length > 0 && typeof payload.azp === "string" && !allowedParties.includes(payload.azp)) {
      log("auth_failed", { code: "azp_not_allowed" });
      return null;
    }
    return payload.sub;
  } catch (error) {
    const code = typeof error === "object" && error !== null && "code" in error ? String(error.code) : "unknown";
    log("auth_failed", { code });
    return null;
  }
}

/** Reads at most `limit` bytes so an oversized or chunked body is rejected before it is buffered. */
async function readBody(request: Request, limit: number): Promise<Uint8Array | null> {
  if (!request.body) return new Uint8Array();
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > limit) {
      await reader.cancel();
      return null;
    }
    chunks.push(value);
  }
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return bytes;
}

async function readPayload(request: Request): Promise<{ payload?: string; status?: number }> {
  if (!request.headers.get("content-type")?.toLowerCase().startsWith("application/json")) return { status: 415 };
  const declared = Number(request.headers.get("content-length") ?? "0");
  if (declared > MAX_BODY_BYTES) return { status: 413 };
  const bytes = await readBody(request, MAX_BODY_BYTES);
  if (bytes === null) return { status: 413 };
  try {
    const body: unknown = JSON.parse(decoder.decode(bytes));
    if (!body || typeof body !== "object" || !("payload" in body) || typeof body.payload !== "string" || body.payload.length === 0) {
      return { status: 400 };
    }
    if (encoder.encode(body.payload).byteLength > MAX_PAYLOAD_BYTES) return { status: 413 };
    return { payload: body.payload };
  } catch {
    return { status: 400 };
  }
}

/** The YouTube envelope must belong to the verified caller and carry a cookie, matching what the app checks on restore. */
function payloadAccepted(provider: string, userId: string, payload: string): boolean {
  if (provider !== "youtube") return true;
  try {
    const envelope: unknown = JSON.parse(payload);
    if (!envelope || typeof envelope !== "object") return false;
    const { ownerId, data } = envelope as { ownerId?: unknown; data?: unknown };
    if (ownerId !== userId) return false;
    if (!data || typeof data !== "object") return false;
    const cookie = (data as { cookie?: unknown }).cookie;
    return typeof cookie === "string" && cookie.trim().length > 0;
  } catch {
    return false;
  }
}

async function handle(request: Request, env: Env): Promise<Response> {
  if (!env.ENCRYPTION_KEY || env.ENCRYPTION_KEY.length < MIN_KEY_LENGTH) {
    log("misconfigured", { reason: "encryption_key" });
    return json({ error: "server_error" }, 500);
  }

  // The Android app never sends an Origin header; a browser always does. Refuse browser callers outright.
  if (request.headers.has("origin")) return json({ error: "forbidden" }, 403);

  // Many phones share one carrier IP, so the IP limit is loose and only stops floods. The user limit is the strict one.
  const address = request.headers.get("cf-connecting-ip");
  if (address && !(await withinRateLimit(env.IP_RATE_LIMITER, `ip:${address}`))) {
    log("rate_limited", { scope: "ip" });
    return tooManyRequests();
  }

  const userId = await authenticate(request, env);
  if (!userId) return unauthorized();

  if (!(await withinRateLimit(env.USER_RATE_LIMITER, `user:${userId}`))) {
    log("rate_limited", { scope: "user" });
    return tooManyRequests();
  }

  const url = new URL(request.url);
  const segments = url.pathname.split("/").filter(Boolean);
  const isConnections = segments.length === 1 && segments[0] === "connections";
  const isProvider = segments.length === 2 && segments[0] === "connections";
  const isAccount = segments.length === 1 && segments[0] === "account";
  if (!isConnections && !isProvider && !isAccount) return json({ error: "not_found" }, 404);

  if (isConnections) {
    if (request.method !== "GET") return json({ error: "method_not_allowed" }, 405);
    const rows = await env.DB.prepare("SELECT provider, payload, updated_at FROM connections WHERE user_id = ?")
      .bind(userId)
      .all<ConnectionRow>();
    const providers: Record<string, { payload: string; updatedAt: number }> = {};
    for (const row of rows.results) {
      const decrypted = await decryptStored(env, userId, row.provider, row.payload);
      if (decrypted === null) {
        log("decrypt_failed", { provider: row.provider });
        continue;
      }
      providers[row.provider] = { payload: decrypted.plain, updatedAt: row.updated_at };
      if (decrypted.usedPreviousKey) {
        try {
          const rewrapped = await encrypt(env.ENCRYPTION_KEY, userId, row.provider, decrypted.plain);
          await env.DB.prepare("UPDATE connections SET payload = ? WHERE user_id = ? AND provider = ? AND payload = ?")
            .bind(rewrapped, userId, row.provider, row.payload)
            .run();
        } catch {
          log("rewrap_failed", { provider: row.provider });
        }
      }
    }
    return json({ providers });
  }

  if (isAccount) {
    if (request.method !== "DELETE") return json({ error: "method_not_allowed" }, 405);
    await env.DB.prepare("DELETE FROM connections WHERE user_id = ?").bind(userId).run();
    return json({ ok: true });
  }

  let provider: string;
  try {
    provider = decodeURIComponent(segments[1]);
  } catch {
    return json({ error: "bad_request" }, 400);
  }
  if (!allowedProviders.has(provider)) return json({ error: "bad_request" }, 400);
  if (request.method !== "PUT" && request.method !== "DELETE") return json({ error: "method_not_allowed" }, 405);

  if (request.method === "DELETE") {
    await env.DB.prepare("DELETE FROM connections WHERE user_id = ? AND provider = ?")
      .bind(userId, provider)
      .run();
    return json({ ok: true });
  }

  const parsed = await readPayload(request);
  if (parsed.status) {
    const error = parsed.status === 413 ? "payload_too_large" : parsed.status === 415 ? "unsupported_media_type" : "bad_request";
    return json({ error }, parsed.status);
  }
  if (!payloadAccepted(provider, userId, parsed.payload!)) return json({ error: "invalid_payload" }, 400);

  const now = Math.floor(Date.now() / 1000);
  const encrypted = await encrypt(env.ENCRYPTION_KEY, userId, provider, parsed.payload!);
  const saved = await env.DB.prepare(
    "INSERT INTO connections (user_id, provider, payload, updated_at) VALUES (?, ?, ?, ?) " +
      "ON CONFLICT(user_id, provider) DO UPDATE SET payload = excluded.payload, updated_at = excluded.updated_at " +
      "WHERE connections.updated_at <= ? RETURNING updated_at",
  )
    .bind(userId, provider, encrypted, now, now - 5)
    .first<{ updated_at: number }>();
  if (!saved) return tooManyRequests();
  return json({ ok: true, updatedAt: now });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    try {
      return await handle(request, env);
    } catch (error) {
      // The error name is safe to log; the message could contain request data, so it is never logged.
      log("unhandled_error", { name: error instanceof Error ? error.name : "unknown" });
      return json({ error: "server_error" }, 500);
    }
  },
};
