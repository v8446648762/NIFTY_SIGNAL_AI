# MGrow Upstox read-only Worker

This is the single Cloudflare Worker used by MGrow for both the existing HTTPS feed and the WebSocket stream.

## Existing endpoints — preserved
- `GET /health`
- `GET /v1/nifty/quote`
- `GET /v1/nifty/candles`

## Added read-only endpoints
- `GET /indices`: verified index quote snapshots for the allowlisted Indian indices.
- `GET /option-chain?expiry=nearest`: NIFTY option-chain snapshot.
- `GET /ws` with `Upgrade: websocket`: obtains a one-time Upstox V3 authorization URL server-side, resolves allowlisted indices and nearest NIFTY option contracts, subscribes in full mode, and relays binary Protobuf frames.

## Secrets and limits
Reuse the existing Cloudflare encrypted secret `UPSTOX_ANALYTICS_TOKEN`. No second Worker secret is needed. Reuse the existing `QUOTE_LIMITER` binding; supplemental endpoints use a separate key prefix within that binding. Keep the secret out of Git, Android, and chat.

## Deploy
From this directory: `npm ci && npm test`. Then deploy this project to the existing Worker `mgrow-upstox-readonly` only after tests pass. Do not create a second Worker or change the existing HTTPS endpoint routes.

No order, trade, funds, or portfolio endpoints are exposed. WebSocket LIVE must only be shown by the app after a fresh timestamp-validated Upstox tick is received.
