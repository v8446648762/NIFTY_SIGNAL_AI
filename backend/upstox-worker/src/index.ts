// MGrow read-only Worker: existing HTTPS routes and /ws relay deploy together to the same Worker.
export interface Env {
  UPSTOX_ANALYTICS_TOKEN: string;
  QUOTE_LIMITER: { limit(options: { key: string }): Promise<{ success: boolean }> };
}

const UPSTOX_BASE = "https://api.upstox.com/v3";
const NIFTY_50_KEY = "NSE_INDEX|Nifty 50";
const UPSTREAM_TIMEOUT_MS = 5_000;
const MAX_QUOTE_AGE_MS = 60_000;
const CANDLE_CACHE_TTL_MS = 55_000;
const CANDLE_CACHE_MAX_STALE_MS = 10 * 60_000;
let fiveMinuteRetryAfter = 0;
let candleCache: { body: Record<string, unknown>; cachedAt: number } | null = null;
let candleFetchInFlight: Promise<Record<string, unknown>> | null = null;
let oneMinuteRetryAfter = 0;
const ONE_MINUTE_RETRY_COOLDOWN_MS = 5 * 60_000;

class UpstreamHttpError extends Error {
  constructor(readonly status: number, readonly interval: "1" | "5", readonly retryAfterSeconds: number, readonly detail: string | null) {
    super("Upstream HTTP request failed");
    this.name = "UpstreamHttpError";
  }
}
const MAX_FUTURE_SKEW_MS = 5_000;

function json(body: unknown, status = 200, extraHeaders: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store, max-age=0",
      pragma: "no-cache",
      "x-content-type-options": "nosniff",
      "referrer-policy": "no-referrer",
      ...extraHeaders,
    },
  });
}

export default { fetch: handleRequest };

export async function handleRequest(request: Request, env: Env): Promise<Response> {
  const url = new URL(request.url);

  if (url.pathname === "/health" && request.method === "GET") {
    return json({ service: "mgrow-upstox-proxy", status: "ready", brokerConnected: false });
  }

  if (url.pathname === "/ws" || url.pathname === "/ws-check" || url.pathname === "/indices" || url.pathname === "/option-chain") {
    return handleSupplementalRequest(request, env);
  }
  if (request.method !== "GET") return json({ error: "method_not_allowed" }, 405);
  if (url.pathname !== "/v1/nifty/quote" && url.pathname !== "/v1/nifty/candles") return json({ error: "not_found" }, 404);
  if (!env.UPSTOX_ANALYTICS_TOKEN) {
    return json({ error: "upstox_token_not_configured" }, 503);
  }
  if (!env.QUOTE_LIMITER || typeof env.QUOTE_LIMITER.limit !== "function") return json({ error: "rate_limiter_not_configured" }, 503);
  if (url.pathname === "/v1/nifty/candles") {
    const now = Date.now();
    if (candleCache && now - candleCache.cachedAt <= CANDLE_CACHE_TTL_MS) {
      return json({ ...candleCache.body, cache: "hit" });
    }
    // Cached read-only candles do not call Upstox; do not spend the upstream
    // request budget (or return HTTP 429) for a cache hit.
    try {
      const clientIp = request.headers.get("CF-Connecting-IP") ?? "unknown";
      const rateLimit = await env.QUOTE_LIMITER.limit({ key: `nifty-readonly:candles:${clientIp}` });
      if (!rateLimit.success) return json({ error: "rate_limit_exceeded", source: "cloudflare_quote_limiter" }, 429, { "retry-after": "60" });
    } catch { return json({ error: "rate_limiter_unavailable" }, 503); }
    if (now < fiveMinuteRetryAfter) {
      const retryAfterSeconds = Math.max(1, Math.ceil((fiveMinuteRetryAfter - now) / 1000));
      if (candleCache && now - candleCache.cachedAt <= CANDLE_CACHE_MAX_STALE_MS) {
        return json({ ...candleCache.body, warnings: [...((candleCache.body.warnings as string[] | undefined) ?? []), "five_minute_temporarily_unavailable"], cache: "stale-if-error" });
      }
      return json({ error: "upstream_rate_limited", upstreamStatus: 429, interval: "5", retryAfterSeconds }, 429, { "retry-after": String(retryAfterSeconds) });
    }
    try {
      if (!candleFetchInFlight) {
        candleFetchInFlight = (async () => {
          // 5m is the primary chart feed. A 1m rate-limit must never block it.
          const fiveMinute = await fetchIntradayCandles("5", env.UPSTOX_ANALYTICS_TOKEN);
          if (!fiveMinute) throw new Error("invalid_upstream_candle_payload");
          let oneMinute: Awaited<ReturnType<typeof fetchIntradayCandles>> = null;
          let oneMinuteUnavailable = false;
          if (Date.now() >= oneMinuteRetryAfter) {
            try {
              oneMinute = await fetchIntradayCandles("1", env.UPSTOX_ANALYTICS_TOKEN);
              if (!oneMinute) oneMinuteUnavailable = true;
              oneMinuteRetryAfter = oneMinuteUnavailable ? Date.now() + ONE_MINUTE_RETRY_COOLDOWN_MS : 0;
            } catch (error) {
              oneMinuteUnavailable = true;
              oneMinuteRetryAfter = Date.now() + ONE_MINUTE_RETRY_COOLDOWN_MS;
              // A 1m failure is non-fatal; keep the verified 5m feed available.
            }
          } else {
            oneMinuteUnavailable = true;
          }
          return {
            provider: "upstox",
            instrumentKey: NIFTY_50_KEY,
            receivedAt: new Date().toISOString(),
            data: { oneMinuteCandles: oneMinute ?? [], fiveMinuteCandles: fiveMinute },
            ...(oneMinuteUnavailable ? { warnings: ["one_minute_temporarily_unavailable"] } : {}),
          };
        })();
      }
      const body = await candleFetchInFlight;
      candleCache = { body, cachedAt: Date.now() };
      return json({ ...body, cache: "refreshed" });
    } catch (error) {
      if (error instanceof Error && error.name === "AbortError") {
        return json({ error: "upstream_timeout" }, 504);
      }
      if (error instanceof UpstreamHttpError) {
        if (error.interval === "5" && error.status === 429) {
          fiveMinuteRetryAfter = Date.now() + error.retryAfterSeconds * 1000;
          if (candleCache && Date.now() - candleCache.cachedAt <= CANDLE_CACHE_MAX_STALE_MS) {
            return json({ ...candleCache.body, warnings: [...((candleCache.body.warnings as string[] | undefined) ?? []), "five_minute_temporarily_unavailable"], cache: "stale-if-error" });
          }
        }
        const status = error.status === 429 ? 429 : 502;
        return json({ error: error.status === 429 ? "upstream_rate_limited" : "upstream_candle_request_failed", upstreamStatus: error.status, interval: error.interval, retryAfterSeconds: error.retryAfterSeconds, ...(error.detail ? { upstreamDetail: error.detail } : {}) }, status, error.status === 429 ? { "retry-after": String(error.retryAfterSeconds) } : {});
      }
      if (error instanceof Error && error.message === "invalid_upstream_candle_payload") {
        return json({ error: "invalid_upstream_candle_payload" }, 502);
      }
      return json({ error: "upstream_candle_request_failed", upstreamStatus: null }, 502);
    } finally {
      candleFetchInFlight = null;
    }
  }

  try {
    const clientIp = request.headers.get("CF-Connecting-IP") ?? "unknown";
    const rateLimit = await env.QUOTE_LIMITER.limit({ key: `nifty-readonly:quote:${clientIp}` });
    if (!rateLimit.success) return json({ error: "rate_limit_exceeded", source: "cloudflare_quote_limiter" }, 429, { "retry-after": "60" });
  } catch { return json({ error: "rate_limiter_unavailable" }, 503); }

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);
  try {
    const upstream = await fetch(
      `${UPSTOX_BASE}/market-quote/quotes?instrument_key=${encodeURIComponent(NIFTY_50_KEY)}`,
      {
        method: "GET",
        headers: {
          Accept: "application/json",
          Authorization: `Bearer ${env.UPSTOX_ANALYTICS_TOKEN}`,
        },
        signal: controller.signal,
      },
    );
    if (!upstream.ok) {
      return json({ error: "upstream_market_data_error", upstreamStatus: upstream.status }, 502);
    }
    const payload: unknown = await upstream.json();
    const quote = extractValidQuote(payload);
    if (!quote) return json({ error: "invalid_upstream_payload" }, 502);
    return json({
      provider: "upstox",
      instrumentKey: NIFTY_50_KEY,
      receivedAt: new Date().toISOString(),
      quoteTimestamp: quote.timestamp,
      data: quote,
    });
  } catch (error) {
    if (error instanceof Error && error.name === "AbortError") {
      return json({ error: "upstream_timeout" }, 504);
    }
    return json({ error: "upstream_request_failed" }, 502);
  } finally {
    clearTimeout(timeout);
  }
}

/** Fetches a fixed NIFTY index interval; caller cannot choose arbitrary instruments. */
async function fetchIntradayCandles(
  interval: "1" | "5",
  token: string,
): Promise<Array<{ timestamp: string; open: number; high: number; low: number; close: number; volume: number; openInterest: number }> | null> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);
  try {
    const instrument = encodeURIComponent(NIFTY_50_KEY);
    const upstream = await fetch(
      `${UPSTOX_BASE}/historical-candle/intraday/${instrument}/minutes/${interval}`,
      {
        method: "GET",
        headers: { Accept: "application/json", Authorization: `Bearer ${token}` },
        signal: controller.signal,
      },
    );
    if (!upstream.ok) {
      const retryHeader = Number.parseInt(upstream.headers.get("retry-after") ?? "", 10);
      const retryAfterSeconds = Number.isFinite(retryHeader) ? Math.min(300, Math.max(1, retryHeader)) : 60;
      const responseText = await upstream.text();
      let detail: string | null = null;
      try {
        const parsed = JSON.parse(responseText) as Record<string, unknown>;
        const errors = Array.isArray(parsed.errors) ? parsed.errors : [];
        const first = errors[0] as Record<string, unknown> | undefined;
        const candidate = first?.message ?? parsed.message ?? parsed.error;
        if (typeof candidate === "string") detail = candidate.slice(0, 240);
      } catch { /* Do not expose arbitrary upstream response bodies. */ }
      throw new UpstreamHttpError(upstream.status, interval, retryAfterSeconds, detail);
    }
    const payload: unknown = await upstream.json();
    return extractValidCandles(payload);
  } finally {
    clearTimeout(timeout);
  }
}

/** Upstox V3 candle rows are [timestamp, open, high, low, close, volume, OI]. */
export function extractValidCandles(payload: unknown): Array<{
  timestamp: string; open: number; high: number; low: number; close: number; volume: number; openInterest: number;
}> | null {
  if (!payload || typeof payload !== "object") return null;
  const root = payload as Record<string, unknown>;
  if (root.status !== "success" || !root.data || typeof root.data !== "object") return null;
  const raw = (root.data as Record<string, unknown>).candles;
  if (!Array.isArray(raw)) return null;

  const candles = [];
  for (const row of raw) {
    if (!Array.isArray(row) || row.length < 6 || typeof row[0] !== "string") return null;
    const [timestamp, open, high, low, close, volume, openInterest = 0] = row;
    const time = Date.parse(timestamp);
    if (!Number.isFinite(time) || time > Date.now() + MAX_FUTURE_SKEW_MS) return null;
    if ([open, high, low, close].some((value) => typeof value !== "number" || !Number.isFinite(value) || value <= 0)) return null;
    if (typeof open !== "number" || typeof high !== "number" || typeof low !== "number" || typeof close !== "number") return null;
    if (high < Math.max(open, close, low) || low > Math.min(open, close, high)) return null;
    if (typeof volume !== "number" || !Number.isFinite(volume) || volume < 0) return null;
    if (typeof openInterest !== "number" || !Number.isFinite(openInterest) || openInterest < 0) return null;
    candles.push({ timestamp, open, high, low, close, volume, openInterest });
  }
  candles.sort((a, b) => Date.parse(a.timestamp) - Date.parse(b.timestamp));
  return candles.slice(-180);
}

function extractValidQuote(payload: unknown): Record<string, unknown> | null {
  if (!payload || typeof payload !== "object") return null;
  const root = payload as Record<string, unknown>;
  if (root.status !== "success" || !root.data || typeof root.data !== "object") return null;
  const data = root.data as Record<string, unknown>;
  const responseKey = NIFTY_50_KEY.replace("|", ":");
  const quote = data[responseKey];
  if (!quote || typeof quote !== "object" || Array.isArray(quote)) return null;
  const record = quote as Record<string, unknown>;
  if (typeof record.last_price !== "number" || !Number.isFinite(record.last_price) || record.last_price <= 0) return null;
  if (typeof record.timestamp !== "string") return null;
  const quoteTime = Date.parse(record.timestamp);
  if (!Number.isFinite(quoteTime)) return null;
  const age = Date.now() - quoteTime;
  if (age > MAX_QUOTE_AGE_MS || age < -MAX_FUTURE_SKEW_MS) return null;
  return record;
}


const API = "https://api.upstox.com";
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

let indexInstrumentCache: { items: Array<{ name: string; instrument_key: string }>; cachedAt: number } | null = null;
let nearestNiftyExpiryCache: { expiry: string; cachedAt: number } | null = null;
const INDEX_CACHE_TTL_MS = 6 * 60 * 60_000;
const EXPIRY_CACHE_TTL_MS = 12 * 60 * 60_000;

type Instrument = { instrument_key?: string; instrument_type?: string; name?: string; trading_symbol?: string };
type OptionRow = {
  strike_price?: number;
  expiry?: string;
  underlying_spot_price?: number;
  call_options?: { instrument_key?: string; market_data?: Record<string, unknown>; option_greeks?: Record<string, unknown> };
  put_options?: { instrument_key?: string; market_data?: Record<string, unknown>; option_greeks?: Record<string, unknown> };
};

async function upstoxGet(path: string, token: string): Promise<any> {
  const response = await fetch(`${API}${path}`, {
    headers: { Accept: "application/json", Authorization: `Bearer ${token}` },
  });
  if (!response.ok) throw new Error(`upstream_${response.status}`);
  return response.json();
}

async function resolveIndices(token: string): Promise<Array<{ name: string; instrument_key: string }>> {
  if (indexInstrumentCache && Date.now() - indexInstrumentCache.cachedAt < INDEX_CACHE_TTL_MS) {
    return indexInstrumentCache.items;
  }
  const results = await Promise.all(INDEX_SEARCHES.map(async (item): Promise<{ name: string; instrument_key: string } | null> => {
    try {
      const query = new URLSearchParams({ query: item.query, exchanges: item.exchange, segments: "INDEX", records: "30" });
      const payload = await upstoxGet(`/v2/instruments/search?${query.toString()}`, token);
      const rows = (Array.isArray(payload.data) ? payload.data : []) as Instrument[];
      const exact = rows.find((row) => row.instrument_type === "INDEX" &&
        (row.name?.toLowerCase() === item.query.toLowerCase() ||
         row.trading_symbol?.toLowerCase() === item.query.toLowerCase() ||
         row.instrument_key === (item.name === "NIFTY 50" ? NIFTY_50_KEY : "")));
      const chosen = exact;
      return chosen?.instrument_key ? { name: item.name, instrument_key: chosen.instrument_key } : null;
    } catch {
      return null;
    }
  }));
  const resolved = results.filter((item): item is { name: string; instrument_key: string } => item !== null);
  if (resolved.length > 0) indexInstrumentCache = { items: resolved, cachedAt: Date.now() };
  return resolved;
}

async function getNiftyOptionChain(token: string, requestedExpiry: string): Promise<{ expiry: string; rows: OptionRow[] }> {
  let expiry = requestedExpiry;
  if (expiry === "nearest") {
    if (nearestNiftyExpiryCache && Date.now() - nearestNiftyExpiryCache.cachedAt < EXPIRY_CACHE_TTL_MS) {
      expiry = nearestNiftyExpiryCache.expiry;
    } else {
      const contractsQuery = new URLSearchParams({ instrument_key: NIFTY_50_KEY });
      const contracts = await upstoxGet(`/v2/option/contract?${contractsQuery.toString()}`, token);
      const todayIndia = new Date(Date.now() + 330 * 60_000).toISOString().slice(0, 10);
      const expiries: string[] = Array.from(new Set<string>((Array.isArray(contracts.data) ? contracts.data : [])
        .map((item: { expiry?: string }) => item.expiry)
        .filter((value: unknown): value is string => typeof value === "string" && /^\\d{4}-\\d{2}-\\d{2}$/.test(value) && value >= todayIndia)))
        .sort();
      expiry = expiries[0] ?? "";
      if (expiry) nearestNiftyExpiryCache = { expiry, cachedAt: Date.now() };
    }
  }
  if (!/^\\d{4}-\\d{2}-\\d{2}$/.test(expiry)) throw new Error("no_valid_option_expiry");
  const query = new URLSearchParams({ instrument_key: NIFTY_50_KEY, expiry_date: expiry });
  const payload = await upstoxGet(`/v2/option/chain?${query.toString()}`, token);
  return { expiry, rows: Array.isArray(payload.data) ? payload.data as OptionRow[] : [] };
}


async function handleSupplementalRequest(request: Request, env: Env): Promise<Response> {
  const url = new URL(request.url);
  if (request.method !== "GET") return json({ error: "method_not_allowed" }, 405);
  if (!env.UPSTOX_ANALYTICS_TOKEN) return json({ error: "upstox_token_not_configured" }, 503);
  if (!env.QUOTE_LIMITER || typeof env.QUOTE_LIMITER.limit !== "function") return json({ error: "rate_limiter_not_configured" }, 503);
  try {
    const clientIp = request.headers.get("CF-Connecting-IP") ?? "unknown";
    const limited = await env.QUOTE_LIMITER.limit({ key: `nifty-readonly:supplemental:${clientIp}` });
    if (!limited.success) return json({ error: "rate_limit_exceeded" }, 429, { "retry-after": "60" });
  } catch { return json({ error: "rate_limiter_unavailable" }, 503); }

  if (url.pathname === "/ws-check") {
    try {
      const authPayload = await upstoxGet("/v3/feed/market-data-feed/authorize", env.UPSTOX_ANALYTICS_TOKEN);
      const authorizedUri = authPayload.data?.authorized_redirect_uri;
      if (authPayload.status !== "success" || typeof authorizedUri !== "string") {
        return json({ status: "failed", stage: "authorization_response_invalid" }, 502);
      }
      const authorizedUrl = new URL(authorizedUri);
      if (authorizedUrl.protocol !== "wss:" || !authorizedUrl.hostname.endsWith(".upstox.com")) {
        return json({ status: "failed", stage: "authorized_websocket_url_invalid" }, 502);
      }
      return json({ status: "authorized", stage: "upstox_authorization_ok", websocketHost: authorizedUrl.hostname });
    } catch (error) {
      const message = error instanceof Error ? error.message : "unknown_error";
      const safeCode = /^upstream_\\d{3}$/.test(message) ? message : "authorization_request_failed";
      return json({ status: "failed", stage: safeCode }, 502);
    }
  }

  if (url.pathname === "/indices" || url.pathname === "/option-chain") {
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
            ohlc: q?.ohlc ?? null,
            volume: q?.volume ?? null,
            last_trade_time: q?.last_trade_time ?? null,
          };
        });
        return json({ status: "success", received_at: Date.now(), indices });
      }
      const expiry = url.searchParams.get("expiry") ?? "nearest";
      const chain = await getNiftyOptionChain(env.UPSTOX_ANALYTICS_TOKEN, expiry);
      return json({ status: "success", underlying: NIFTY_50_KEY, expiry: chain.expiry, received_at: Date.now(), data: chain.rows });
    } catch (error) {
      const message = error instanceof Error ? error.message : "upstream_error";
      return json({ status: "unavailable", error: message }, 502);
    }
  }

  if (url.pathname !== "/ws") return json({ error: "not_found" }, 404);
  if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") return json({ error: "websocket_upgrade_required" }, 426);

    let upstream: WebSocket | null = null;
    try {
      // Keep the live WebSocket subscription isolated to NIFTY 50.
      // Upstox limits the "full" mode to 50 instrument keys; indices and
      // option-chain data are served by their existing separate endpoints.
      const authPayload = await upstoxGet("/v3/feed/market-data-feed/authorize", env.UPSTOX_ANALYTICS_TOKEN);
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

      const instrumentKeys = [NIFTY_50_KEY];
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
}
