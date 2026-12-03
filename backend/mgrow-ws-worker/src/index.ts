export interface Env {
  UPSTOX_ANALYTICS_TOKEN: string;
  WS_LIMITER: { limit(options: { key: string }): Promise<{ success: boolean }> };
}

const AUTH_URL = "https://api.upstox.com/v3/feed/market-data-feed/authorize";
const NIFTY_50_KEY = "NSE_INDEX|Nifty 50";

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (url.pathname === "/health" && request.method === "GET") {
      return json({ service: "mgrow-upstox-ws-readonly", status: "ready", brokerConnected: false });
    }
    if (url.pathname !== "/ws" || request.method !== "GET") {
      return json({ error: "not_found" }, 404);
    }
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return json({ error: "websocket_upgrade_required" }, 426);
    }
    if (!env.UPSTOX_ANALYTICS_TOKEN) return json({ error: "upstox_token_not_configured" }, 503);
    if (!env.WS_LIMITER || typeof env.WS_LIMITER.limit !== "function") {
      return json({ error: "rate_limiter_not_configured" }, 503);
    }

    const clientIp = request.headers.get("CF-Connecting-IP") ?? "unknown";
    try {
      const limited = await env.WS_LIMITER.limit({ key: `mgrow-ws:${clientIp}` });
      if (!limited.success) return json({ error: "rate_limit_exceeded" }, 429);
    } catch {
      return json({ error: "rate_limiter_unavailable" }, 503);
    }

    let upstream: WebSocket | null = null;
    try {
      const authResponse = await fetch(AUTH_URL, {
        method: "GET",
        headers: {
          Accept: "application/json",
          Authorization: `Bearer ${env.UPSTOX_ANALYTICS_TOKEN}`,
        },
      });
      if (!authResponse.ok) return json({ error: "upstox_websocket_authorization_failed", upstreamStatus: authResponse.status }, 502);

      const authPayload = await authResponse.json() as {
        status?: string;
        data?: { authorized_redirect_uri?: string };
      };
      const authorizedUri = authPayload.data?.authorized_redirect_uri;
      if (authPayload.status !== "success" || typeof authorizedUri !== "string") {
        return json({ error: "invalid_upstox_authorization_response" }, 502);
      }
      const authorizedUrl = new URL(authorizedUri);
      if (authorizedUrl.protocol !== "wss:" || !authorizedUrl.hostname.endsWith(".upstox.com")) {
        return json({ error: "invalid_upstox_websocket_host" }, 502);
      }

      const upstreamResponse = await fetch(authorizedUrl.toString(), {
        headers: { Upgrade: "websocket" },
      });
      upstream = upstreamResponse.webSocket;
      if (upstreamResponse.status !== 101 || !upstream) {
        return json({ error: "upstox_websocket_handshake_failed", upstreamStatus: upstreamResponse.status }, 502);
      }

      const pair = new WebSocketPair();
      const client = pair[0];
      const server = pair[1];
      server.accept();
      upstream.accept();

      const closeBoth = (code = 1000, reason = "connection closed") => {
        try { if (server.readyState === WebSocket.OPEN) server.close(code, reason); } catch { /* already closed */ }
        try { if (upstream && upstream.readyState === WebSocket.OPEN) upstream.close(code, reason); } catch { /* already closed */ }
      };

      server.addEventListener("message", () => closeBoth(1008, "client messages are not supported"));
      server.addEventListener("close", () => {
        try { if (upstream && upstream.readyState === WebSocket.OPEN) upstream.close(1000, "client disconnected"); } catch { /* already closed */ }
      });
      server.addEventListener("error", () => closeBoth(1011, "client socket error"));

      upstream.addEventListener("message", (event: MessageEvent) => {
        try {
          if (server.readyState === WebSocket.OPEN) server.send(event.data);
        } catch {
          closeBoth(1011, "relay failed");
        }
      });
      upstream.addEventListener("close", (event: CloseEvent) => closeBoth(event.code || 1000, event.reason || "Upstox disconnected"));
      upstream.addEventListener("error", () => closeBoth(1011, "Upstox socket error"));

      upstream.send(JSON.stringify({
        guid: crypto.randomUUID(),
        method: "sub",
        data: { mode: "full", instrumentKeys: [NIFTY_50_KEY] },
      }));

      return new Response(null, { status: 101, webSocket: client });
    } catch {
      try { if (upstream && upstream.readyState === WebSocket.OPEN) upstream.close(1011, "proxy setup failed"); } catch { /* no-op */ }
      return json({ error: "websocket_proxy_setup_failed" }, 502);
    }
  },
} satisfies ExportedHandler<Env>;
