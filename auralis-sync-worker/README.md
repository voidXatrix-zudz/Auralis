# AURALIS sync Worker

Stores provider connection payloads (the YouTube session cookie today, Spotify later) encrypted in D1 and scopes every connection to the verified Clerk user, so a Clerk sign-in on any device restores them.

## Endpoints

All endpoints need a Clerk session JWT in `Authorization: Bearer <token>`. Browser requests (anything with an `Origin` header) are refused.

- `GET /connections` returns the caller's decryptable provider connections.
- `PUT /connections/:provider` stores an encrypted connection for `youtube` or `spotify`. JSON body `{"payload": "<string>"}`, `Content-Type: application/json`, 64 KiB max.
- `DELETE /connections/:provider` removes one provider connection.
- `DELETE /account` removes every connection for the caller.

## Security model

- **Identity** comes only from the verified JWT `sub`. Tokens must be RS256, signed by the configured Clerk issuer, unexpired, and issued within the last 10 minutes.
- **Encryption**: AES-256-GCM, with a per-user, per-provider key derived (HKDF) from `ENCRYPTION_KEY`. The user and provider are bound into the ciphertext, so a row copied to another user cannot be decrypted.
- **Payload check**: a `youtube` payload must name the caller as `ownerId` and contain a cookie, or it is rejected.
- **Limits**: 64 KiB body cap enforced while streaming, 5 s minimum between saves per connection, a loose per-IP throttle (240 requests per 60 s, because many phones share one carrier IP) and a strict per-user throttle (30 requests per 60 s), both through Cloudflare rate limit bindings.
- **Logging**: structured event names and error codes only. Tokens, cookies, payloads and user ids are never logged.

## Deploy

```sh
npm install
npx wrangler d1 create auralis-sync      # first time only; copy the id into wrangler.toml
npx wrangler d1 migrations apply DB --remote
npx wrangler secret put ENCRYPTION_KEY
npm test && npm run typecheck && npm run dry-run
npm run deploy
```

Generate the key with `node -e "console.log(require('node:crypto').randomBytes(32).toString('base64url'))"`. It must be at least 32 characters and must never be committed. For local `wrangler dev`, put it in `.dev.vars` (git-ignored). Tests need Node 22.6 or newer.

## Rotating ENCRYPTION_KEY

1. `npx wrangler secret put ENCRYPTION_KEY_PREVIOUS` with the current key.
2. `npx wrangler secret put ENCRYPTION_KEY` with a new key, then deploy.
3. Rows are re-encrypted with the new key the next time each user restores. Once users have had time to open the app, `npx wrangler secret delete ENCRYPTION_KEY_PREVIOUS`. Rows nobody has restored by then become unreadable and that user simply reconnects.

## Optional settings

- `CLERK_AUTHORIZED_PARTIES`: comma-separated allowed `azp` values. A token that carries a different `azp` is rejected; a token with no `azp` is still accepted. Leave unset unless you have confirmed what your tokens carry.

## Moving Clerk from development to production

Set `CLERK_ISSUER` in `wrangler.toml` to the production Frontend API URL and deploy. Production user ids differ from development ones, so existing saved connections will not carry over and each user reconnects once.
