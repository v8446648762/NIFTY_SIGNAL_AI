export interface Env {
  UPSTOX_ANALYTICS_TOKEN: string;
  WS_LIMITER: { limit(options: { key: string }): Promise<{ success: boolean }> };
}

const AUTH_URL = "https://api.upstox.com/v3/feed/market-data-feed/authorize";
const API = "https://api.upstox.com";
const NIFTY_50_KEY = "NSE_INDEX|Nifty 50";
const INDEX_SEARCHES = [
  { name: "NIFTY 50", query: "Nifty 50", exchange: "NSE" },
  { name: "NIFTY BANK", query: "Nifty Bank", exchange: "NSE" },
  { name: "NIFTY FINANCIAL SERVICES", query: "Nifty Fin Service", exchange: "NSE" },
  { name: "NIFTY MIDCAP SELECT", query: "Nifty Midcap Select", exchange: "NSE" },
  { name: "NIFTY NEXT 50", query: "Nifty Next 50", exchange: "NSE" },
  { name: "SENSEX", query: "SENSEX", exchange: "BSE" },
  { name: "BANKEX", query: "BANKEX", exchange: "BSE" },
  { name: "NIFTY IT", query: "Nifty IT", exchange: "NSE" },
  { name: "NIFTY AUTO", query: "Nifty Auto", exchange: "NSE" },
  { name: "NIFTY PHARMA", query: "Nifty Pharma", exchange: "NSE" },
] as const;

type Instrument = { instrument_key?: string; instrument_type?: string; name?: string; trading_symbol?: string };
type OptionRow = {
  strike_price?: number;
  expiry?: string;
  underlying_spot_price?: number;
  call_options?: { instrument_key?: string; market_data?: Record<string, unknown>; option_greeks?: Record<string, unknown> };
  put_options?: { instrument_key?: string; market_data?: Record<string, unknown>; option_greeks?: Record<string, unknown> };
};

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

async function upstoxGet(path: string, token: string): Promise<any> {
  const response = await fetch(`${API}${path}`, {
    headers: { Accept: "application/json", Authorization: `Bearer ${token}` },
  });
  if (!response.ok) throw new Error(`upstream_${response.status}`);
  return response.json();
}

async function resolveIndices(token: string): Promise<Array<{ name: string; instrument_key: string }>> {
  const results = await Promise.all(INDEX_SEARCHES.map(async (item): Promise<{ name: string; instrument_key: string } | null> => {
    try {
      const query = new URLSearchParams({ query: item.query, exchanges: item.exchange, segments: "INDEX", records: "30" });
      const payload = await upstoxGet(`/v2/instruments/search?${query.toString()}`, token);
      const rows = (Array.isArray(payload.data) ? payload.data : []) as Instrument[];
      const exact = rows.find((row) => row.instrument_type === "INDEX" &&
        (row.name?.toLowerCase() === item.query.toLowerCase() ||
         row.trading_symbol?.toLowerCase() === item.query.toLowerCase() ||
         row.instrument_key === (item.name === "NIFTY 50" ? NIFTY_50_KEY : "")));
      const chosen = exact ?? rows.find((row) => row.instrument_type === "INDEX");
      return chosen?.instrument_key ? { name: item.name, instrument_key: chosen.instrument_key } : null;
    } catch {
      return null;
    }
  }));
  return results.filter((item): item is { name: string; instrument_key: string } => item !== null);
}

async function getNiftyOptionChain(token: string, requestedExpiry: string): Promise<{ expiry: string; rows: OptionRow[] }> {
  let expiry = requestedExpiry;
  if (expiry === "nearest") {
    const contractsQuery = new URLSearchParams({ instrument_key: NIFTY_50_KEY });
    const contracts = await upstoxGet(`/v2/option/contract?${contractsQuery.toString()}`, token);
    const todayIndia = new Date(Date.now() + 330 * 60_000).toISOString().slice(0, 10);
    const expiries: string[] = Array.from(new Set<string>((Array.isArray(contracts.data) ? contracts.data : [])
      .map((item: { expiry?: string }) => item.expiry)
      .filter((value: unknown): value is string => typeof value === "string" && /^\\d{4}-\\d{2}-\\d{2}$/.test(value) && value >= todayIndia)))
      .sort();
    expiry = expiries[0] ?? "";
  }
  if (!/^\\d{4}-\\d{2}-\\d{2}$/.test(expiry)) throw new Error("no_valid_option_expiry");
  const query = new URLSearchParams({ instrument_key: NIFTY_50_KEY, expiry_date: expiry });
  const payload = await upstoxGet(`/v2/option/chain?${query.toString()}`, token);
  return { expiry, rows: Array.isArray(payload.data) ? payload.data as OptionRow[] : [] };
}

async function allowed(request: Request, env: Env): Promise<Response | null> {
  if (!env.UPSTOX_ANALYTICS_TOKEN) return json({ error: "upstox_token_not_configured" }, 503);
  if (!env.WS_LIMITER || typeof env.WS_LIMITER.limit !== "function") return json({ error: "rate_limiter_not_configured" }, 503);
  try {
    const clientIp = request.headers.get("CF-Connecting-IP") ?? "unknown";
    const limited = await env.WS_LIMITER.limit({ key: `mgrow-ws:${clientIp}` });
    if (!limited.success) return json({ error: "rate_limit_exceeded" }, 429);
    return null;
  } catch {
    return json({ error: "rate_limiter_unavailable" }, 503);
  }
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return json({ service: "mgrow-upstox-ws-readonly", status: "ready", brokerConnected: false });
    }
    if (request.method !== "GET") return json({ error: "method_not_allowed" }, 405);
    if (url.pathname === "/indices" || url.pathname === "/option-chain") {
      const denied = await allowed(request, env);
      if (denied) return denied;
      try {
        if (url.pathname === "/indices") {
          const instruments = await resolveIndices(env.UPSTOX_ANALYTICS_TOKEN);
          if (!instruments.length) return json({ status: "unavailable", indices: [] }, 502);
          const keys = instruments.map((item) => item.instrument_key);
          const quoteQuery = new URLSearchParams({ instrument_key: keys.join(",") });
          const quotes = await upstoxGet(`/v3/market-quote/quotes?${quoteQuery.toString()}`, env.UPSTOX_ANALYTICS_TOKEN);
          const data = quotes.data ?? {};
          const indices = instruments.map((item) => {
            const quoteKey = item.instrument_key.replace("|", ":");
            const q = data[quoteKey];
            return {
              name: item.name,
              instrument_key: item.instrument_key,
              verified: !!q && Number.isFinite(Number(q.last_price)) && Number(q.last_price) > 0,
              ltp: q?.last_price ?? null,
              net_change: q?.net_change ?? null,
              last_trade_time: q?.last_trade_time ?? null,
            };
          });
          return json({ status: "success", received_at: Date.now(), indices });
        }
        const expiry = url.searchParams.get("expiry") ?? "current_week";
        const chain = await getNiftyOptionChain(env.UPSTOX_ANALYTICS_TOKEN, expiry);
        return json({ status: "success", underlying: NIFTY_50_KEY, expiry: chain.expiry, received_at: Date.now(), data: chain.rows });
      } catch (error) {
        const message = error instanceof Error ? error.message : "upstream_error";
        return json({ status: "unavailable", error: message }, 502);
      }
    }

    if (url.pathname !== "/ws") return json({ error: "not_found" }, 404);
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") return json({ error: "websocket_upgrade_required" }, 426);
    const denied = await allowed(request, env);
    if (denied) return denied;

    let upstream: WebSocket | null = null;
    try {
      const [authPayload, indices, optionRows] = await Promise.all([
        upstoxGet("/v3/feed/market-data-feed/authorize", env.UPSTOX_ANALYTICS_TOKEN),
        resolveIndices(env.UPSTOX_ANALYTICS_TOKEN),
        getNiftyOptionChain(env.UPSTOX_ANALYTICS_TOKEN, "nearest").catch(() => ({ expiry: "", rows: [] })),
      ]);
      const authorizedUri = authPayload.data?.authorized_redirect_uri;
      if (authPayload.status !== "success" || typeof authorizedUri !== "string") return json({ error: "invalid_upstox_authorization_response" }, 502);
      const authorizedUrl = new URL(authorizedUri);
      if (authorizedUrl.protocol !== "wss:" || !authorizedUrl.hostname.endsWith(".upstox.com")) return json({ error: "invalid_upstox_websocket_host" }, 502);

      const upstreamResponse = await fetch(authorizedUrl.toString(), { headers: { Upgrade: "websocket" } });
      upstream = upstreamResponse.webSocket;
      if (upstreamResponse.status !== 101 || !upstream) return json({ error: "upstox_websocket_handshake_failed", upstreamStatus: upstreamResponse.status }, 502);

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
        try { if (server.readyState === WebSocket.OPEN) server.send(event.data); }
        catch { closeBoth(1011, "relay failed"); }
      });
      upstream.addEventListener("close", (event: CloseEvent) => closeBoth(event.code || 1000, event.reason || "Upstox disconnected"));
      upstream.addEventListener("error", () => closeBoth(1011, "Upstox socket error"));

      const indexKeys = indices.map((item) => item.instrument_key);
      const optionKeys = optionRows.rows.flatMap((row) => [row.call_options?.instrument_key, row.put_options?.instrument_key]).filter((key): key is string => typeof key === "string");
      const instrumentKeys = [...new Set([NIFTY_50_KEY, ...indexKeys, ...optionKeys])].slice(0, 1500);
      const subscription = new TextEncoder().encode(JSON.stringify({
        guid: crypto.randomUUID(),
        method: "sub",
        data: { mode: "full", instrumentKeys },
      }));
      // Upstox V3 expects the JSON subscription payload in a binary WebSocket frame.
      upstream.send(subscription);
      return new Response(null, { status: 101, webSocket: client });
    } catch {
      try { if (upstream && upstream.readyState === WebSocket.OPEN) upstream.close(1011, "proxy setup failed"); } catch { /* no-op */ }
      return json({ error: "websocket_proxy_setup_failed" }, 502);
    }
  },
} satisfies ExportedHandler<Env>;
