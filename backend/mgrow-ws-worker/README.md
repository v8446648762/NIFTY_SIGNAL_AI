# Archived WebSocket Worker Prototype — Do Not Deploy

This prototype has been integrated into the existing Cloudflare Worker project at `backend/upstox-worker`.

**Do not create or deploy a second Cloudflare Worker from this folder.**

The single production Worker is `mgrow-upstox-readonly`. It now serves:
- Existing HTTPS endpoints: `/health`, `/v1/nifty/quote`, `/v1/nifty/candles`
- Added read-only endpoints: `/indices`, `/option-chain`, and WebSocket `/ws`

The integrated Worker reuses the existing encrypted `UPSTOX_ANALYTICS_TOKEN` secret and `QUOTE_LIMITER` binding. This archived prototype remains only for reference and its CI checks; it is not a deployment target.
