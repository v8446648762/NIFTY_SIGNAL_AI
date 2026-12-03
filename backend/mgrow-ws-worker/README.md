# MGrow Upstox WebSocket proxy (isolated)

This is a separate read-only Worker project. It does not modify or replace `mgrow-upstox-readonly`.

## Secret and protection
Configure `UPSTOX_ANALYTICS_TOKEN` as a Cloudflare encrypted secret on this Worker. Worker secrets are not shared between Workers, so this secret must be configured independently. Never put the token in Android, Git, or chat.
The `WS_LIMITER` binding is mandatory. Confirm the rate-limiter namespace in Cloudflare before deployment.

## Endpoints
- `GET /health`: readiness only; it does not claim a broker connection.
- `GET /indices`: resolves the allowlisted NSE/BSE indices through Upstox Instrument Search and returns verified quote snapshots only.
- `GET /option-chain?expiry=current_week`: read-only NIFTY 50 option chain from Upstox. Allowed expiries: current/next/far week or month, or YYYY-MM-DD.
- `GET /ws` with `Upgrade: websocket`: obtains a one-time Upstox V3 authorization URL server-side, resolves the allowlisted Indian indices, fetches current-week NIFTY option contracts, subscribes to NIFTY 50 + resolved indices + CE/PE contracts in full mode, and relays binary Protobuf frames. Subscription JSON is sent in a binary WebSocket frame as required by Upstox V3.

No order, trade, funds, or portfolio endpoints are exposed. The Worker uses only read-only market data endpoints. It is separate from the existing HTTPS feed and its Worker.

## Deploy
From this directory: `npm ci && npm test`, then configure the encrypted secret and confirmed rate-limiter binding, then `npm run deploy`.

The Android app still needs to consume `/indices` and `/option-chain` responses and decode all subscribed instrument keys before these additional instruments can be shown as LIVE. Do not claim live status until fresh, timestamp-validated ticks are received.
