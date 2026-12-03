# MGrow Upstox WebSocket proxy (isolated)

This is a separate Worker project. It does not modify or replace `mgrow-upstox-readonly`.

## Secrets
Configure `UPSTOX_ANALYTICS_TOKEN` as a Cloudflare encrypted secret on this Worker. The secret must be added independently; Worker secrets are not shared between Workers. Never put the token in Android, Git, or chat.

## Endpoint
- `GET /health`: readiness only.
- `GET /ws` with `Upgrade: websocket`: obtains a one-time Upstox V3 authorized WebSocket URL server-side, connects upstream, subscribes only to `NSE_INDEX|Nifty 50` in `full` mode, and relays binary protobuf frames to the client.

The endpoint is read-only and fixed to NIFTY 50. It exposes no order APIs. Rate limiting is required before public deployment. Do not deploy until the Cloudflare rate-limit binding is confirmed and the encrypted token secret is configured.

## Deploy
From this directory: `npm ci && npm test`, then configure the secret and deploy with `npm run deploy`.

This worker is not yet wired into the Android app. The existing HTTPS adapter, service, and current Worker are deliberately untouched. Android protobuf decoding and a fail-safe parallel integration must be completed and tested before switching any UI to WebSocket.
