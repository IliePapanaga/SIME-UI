const {
  OAUTH_SCOPE,
  timingSafeEqualStr,
  verifyToken,
  verifyPkceS256,
  registerClient,
  verifyClientRedirect,
  verifyClientSecret,
  mintAuthCode,
  mintAccessToken,
  mintRefreshToken,
  mintCsrfToken,
  getRequestOrigin
} = require("../lib/mcp-oauth");

const MAX_BODY_BYTES = 65_536; // 64 KB
const DEFAULT_ORIGIN = "https://agendasime.vercel.app";

function getHeader(req, name) {
  const lower = name.toLowerCase();
  const headers = req?.headers || {};
  for (const [k, v] of Object.entries(headers)) {
    if (k.toLowerCase() === lower) {
      return Array.isArray(v) ? String(v[0] || "") : String(v ?? "");
    }
  }
  return "";
}

function setCommonHeaders(res) {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type, Accept");
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Pragma", "no-cache");
}

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function parseUrlParts(req) {
  const rawUrl = String(req.url || "/");
  try {
    return new URL(rawUrl, "https://placeholder.local");
  } catch {
    return new URL("/", "https://placeholder.local");
  }
}

function getQueryParam(req, parsedUrl, name) {
  if (req.query && Object.prototype.hasOwnProperty.call(req.query, name)) {
    const v = req.query[name];
    return Array.isArray(v) ? String(v[0] || "") : String(v ?? "");
  }
  return parsedUrl.searchParams.get(name) || "";
}

function resolveAction(req, parsedUrl) {
  const explicit = getQueryParam(req, parsedUrl, "action").trim();
  if (explicit) return explicit;
  const p = parsedUrl.pathname;
  if (p === "/.well-known/oauth-protected-resource" || p.startsWith("/.well-known/oauth-protected-resource/")) {
    return "protected-resource";
  }
  if (p === "/.well-known/oauth-authorization-server" || p === "/.well-known/openid-configuration") {
    return "authorization-server";
  }
  if (p === "/oauth/register") return "register";
  if (p === "/oauth/authorize") return "authorize";
  if (p === "/oauth/token") return "token";
  return "";
}

async function readRawBody(req) {
  if (req.body !== undefined && req.body !== null) {
    if (typeof req.body === "string") {
      if (Buffer.byteLength(req.body, "utf8") > MAX_BODY_BYTES) {
        const err = new Error("Payload too large");
        err.status = 413;
        throw err;
      }
      return { raw: req.body, parsedObj: null };
    }
    if (Buffer.isBuffer(req.body)) {
      if (req.body.length > MAX_BODY_BYTES) {
        const err = new Error("Payload too large");
        err.status = 413;
        throw err;
      }
      return { raw: req.body.toString("utf8"), parsedObj: null };
    }
    if (typeof req.body === "object") {
      return { raw: "", parsedObj: req.body };
    }
  }

  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > MAX_BODY_BYTES) {
      const err = new Error("Payload too large");
      err.status = 413;
      throw err;
    }
    chunks.push(buf);
  }
  return { raw: Buffer.concat(chunks).toString("utf8"), parsedObj: null };
}

async function readBodyObject(req) {
  const { raw, parsedObj } = await readRawBody(req);
  if (parsedObj) return parsedObj;
  const trimmed = raw.trim();
  if (!trimmed) return {};
  const ct = getHeader(req, "content-type").toLowerCase();
  if (ct.includes("application/x-www-form-urlencoded")) {
    return Object.fromEntries(new URLSearchParams(trimmed).entries());
  }
  if (ct.includes("application/json")) {
    return JSON.parse(trimmed);
  }
  if (trimmed.startsWith("{")) {
    return JSON.parse(trimmed);
  }
  return Object.fromEntries(new URLSearchParams(trimmed).entries());
}

function parseBasicAuth(req) {
  const header = getHeader(req, "authorization").trim();
  if (!/^basic\s+/i.test(header)) return null;
  const encoded = header.replace(/^basic\s+/i, "").trim();
  let decoded;
  try {
    decoded = Buffer.from(encoded, "base64").toString("utf8");
  } catch {
    return null;
  }
  const idx = decoded.indexOf(":");
  if (idx < 0) return null;
  const rawId = decoded.slice(0, idx);
  const rawSecret = decoded.slice(idx + 1);
  try {
    return {
      clientId: decodeURIComponent(rawId.replace(/\+/g, "%20")),
      clientSecret: decodeURIComponent(rawSecret.replace(/\+/g, "%20"))
    };
  } catch {
    return { clientId: rawId, clientSecret: rawSecret };
  }
}

function sendHtml(res, status, html) {
  res.setHeader("Content-Type", "text/html; charset=utf-8");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; form-action 'self' https:");
  return res.status(status).send(html);
}

function renderConsentPage({ csrf, redirectHost, scope, errorMsg = "" }) {
  const errorBlock = errorMsg
    ? `<div class="error">${escapeHtml(errorMsg)}</div>`
    : "";
  return `<!doctype html>
<html lang="ro">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <title>Autorizare — Agenda SIME MCP</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      display: grid;
      place-items: center;
      background: #000000;
      color: #f4f4f5;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      padding: 20px;
    }
    .card {
      width: 100%;
      max-width: 400px;
      background: #111113;
      border: 1px solid #27272a;
      border-radius: 16px;
      padding: 28px;
    }
    h1 {
      margin: 0 0 8px;
      font-size: 20px;
      font-weight: 600;
      letter-spacing: -0.02em;
    }
    p {
      margin: 0 0 18px;
      color: #a1a1aa;
      font-size: 14px;
      line-height: 1.5;
    }
    .meta {
      background: #18181b;
      border: 1px solid #27272a;
      border-radius: 10px;
      padding: 12px 14px;
      margin-bottom: 18px;
      font-size: 13px;
    }
    .meta div { display: flex; justify-content: space-between; gap: 12px; padding: 3px 0; }
    .meta span:first-child { color: #71717a; }
    .meta code { color: #e4e4e7; font-family: ui-monospace, SFMono-Regular, monospace; word-break: break-all; }
    label { display: block; font-size: 13px; color: #d4d4d8; margin-bottom: 6px; }
    input[type="password"] {
      width: 100%;
      padding: 11px 12px;
      border-radius: 10px;
      border: 1px solid #3f3f46;
      background: #09090b;
      color: #fafafa;
      font-size: 14px;
      outline: none;
    }
    input[type="password"]:focus { border-color: #a1a1aa; }
    .error {
      background: #2c0b0e;
      border: 1px solid #7f1d1d;
      color: #fca5a5;
      border-radius: 10px;
      padding: 10px 12px;
      font-size: 13px;
      margin-bottom: 14px;
    }
    .actions { display: flex; flex-direction: column; gap: 8px; margin-top: 16px; }
    button {
      width: 100%;
      padding: 11px 14px;
      border-radius: 10px;
      font-size: 14px;
      font-weight: 500;
      cursor: pointer;
      border: 1px solid transparent;
    }
    button.primary { background: #fafafa; color: #09090b; }
    button.primary:hover { background: #e4e4e7; }
    button.secondary { background: transparent; color: #a1a1aa; border-color: #27272a; }
    button.secondary:hover { color: #fafafa; border-color: #3f3f46; }
  </style>
</head>
<body>
  <main class="card">
    <h1>Agenda SIME MCP</h1>
    <p>O aplicație solicită acces <strong>read-only</strong> la orar, note, teme, absențe și mesaje.</p>
    <div class="meta">
      <div><span>Destinație</span><code>${escapeHtml(redirectHost)}</code></div>
      <div><span>Permisiune</span><code>${escapeHtml(scope || OAUTH_SCOPE)}</code></div>
    </div>
    ${errorBlock}
    <form method="POST" action="/oauth/authorize">
      <input type="hidden" name="csrf" value="${escapeHtml(csrf)}">
      <label for="api_key">Cheie MCP (<code>MCP_API_KEY</code>)</label>
      <input id="api_key" type="password" name="api_key" autocomplete="current-password" placeholder="Introdu cheia secretă" required autofocus>
      <div class="actions">
        <button class="primary" type="submit" name="decision" value="approve">Autorizează accesul</button>
        <button class="secondary" type="submit" name="decision" value="deny" formnovalidate>Anulează</button>
      </div>
    </form>
  </main>
</body>
</html>`;
}

function redirectWithParams(res, baseUri, params) {
  const target = new URL(baseUri);
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== "") {
      target.searchParams.set(k, String(v));
    }
  }
  res.setHeader("Location", target.toString());
  return res.status(302).end();
}

function createOAuthHandler(envOverride = null) {
  return async function oauthHandler(req, res) {
    setCommonHeaders(res);

    if (req.method === "OPTIONS") {
      return res.status(204).end();
    }

    const env = envOverride || process.env;
    const mcpApiKey = String(env.MCP_API_KEY || "").trim();
    const parsedUrl = parseUrlParts(req);
    const action = resolveAction(req, parsedUrl);
    const origin = getRequestOrigin(req) || DEFAULT_ORIGIN;

    if (action === "protected-resource") {
      if (req.method !== "GET") {
        res.setHeader("Allow", "GET, OPTIONS");
        return res.status(405).json({ error: "invalid_request", error_description: "Method not allowed." });
      }
      let resourcePath = getQueryParam(req, parsedUrl, "resourcePath").trim();
      if (!resourcePath && parsedUrl.pathname.startsWith("/.well-known/oauth-protected-resource/")) {
        resourcePath = parsedUrl.pathname.slice("/.well-known/oauth-protected-resource/".length);
      }
      resourcePath = resourcePath.replace(/^\/+|\/+$/g, "");
      const resource = resourcePath === "mcp" ? `${origin}/mcp` : `${origin}/api/mcp`;
      return res.status(200).json({
        resource,
        resource_name: "Agenda SIME MCP",
        authorization_servers: [origin],
        scopes_supported: [OAUTH_SCOPE],
        bearer_methods_supported: ["header"]
      });
    }

    if (action === "authorization-server") {
      if (req.method !== "GET") {
        res.setHeader("Allow", "GET, OPTIONS");
        return res.status(405).json({ error: "invalid_request", error_description: "Method not allowed." });
      }
      return res.status(200).json({
        issuer: origin,
        authorization_endpoint: `${origin}/oauth/authorize`,
        token_endpoint: `${origin}/oauth/token`,
        registration_endpoint: `${origin}/oauth/register`,
        response_types_supported: ["code"],
        response_modes_supported: ["query"],
        grant_types_supported: ["authorization_code", "refresh_token"],
        token_endpoint_auth_methods_supported: ["none", "client_secret_post", "client_secret_basic"],
        code_challenge_methods_supported: ["S256"],
        scopes_supported: [OAUTH_SCOPE]
      });
    }

    if (!action) {
      return res.status(404).json({ error: "not_found", error_description: "Unknown OAuth endpoint." });
    }

    if (!mcpApiKey) {
      return res.status(503).json({
        error: "server_error",
        error_description: "OAuth is disabled because MCP_API_KEY is not configured."
      });
    }

    if (action === "register") {
      if (req.method !== "POST") {
        res.setHeader("Allow", "POST, OPTIONS");
        return res.status(405).json({ error: "invalid_request", error_description: "Use HTTP POST." });
      }
      let body;
      try {
        body = await readBodyObject(req);
      } catch (err) {
        return res.status(err?.status === 413 ? 413 : 400).json({
          error: "invalid_client_metadata",
          error_description: "Invalid JSON body."
        });
      }
      try {
        const registered = registerClient(body, mcpApiKey);
        return res.status(201).json(registered);
      } catch (err) {
        return res.status(400).json({
          error: "invalid_client_metadata",
          error_description: err?.message || "Invalid client metadata."
        });
      }
    }

    if (action === "authorize") {
      if (req.method === "GET") {
        const responseType = getQueryParam(req, parsedUrl, "response_type").trim();
        const clientId = getQueryParam(req, parsedUrl, "client_id").trim();
        const redirectUri = getQueryParam(req, parsedUrl, "redirect_uri").trim();
        const state = getQueryParam(req, parsedUrl, "state");
        const scope = getQueryParam(req, parsedUrl, "scope").trim() || OAUTH_SCOPE;
        const codeChallenge = getQueryParam(req, parsedUrl, "code_challenge").trim();
        const codeChallengeMethod = getQueryParam(req, parsedUrl, "code_challenge_method").trim();
        const resource = getQueryParam(req, parsedUrl, "resource").trim();

        if (responseType !== "code") {
          return sendHtml(res, 400, "<p>Invalid response_type. Expected code.</p>");
        }
        if (!clientId || !verifyClientRedirect(clientId, redirectUri, mcpApiKey)) {
          return sendHtml(res, 400, "<p>Invalid client_id or redirect_uri.</p>");
        }
        if (!codeChallenge || codeChallengeMethod !== "S256") {
          return sendHtml(res, 400, "<p>PKCE with code_challenge_method=S256 is required.</p>");
        }

        const csrf = mintCsrfToken(
          { client_id: clientId, redirect_uri: redirectUri, state, scope, code_challenge: codeChallenge, resource },
          mcpApiKey
        );
        const redirectHost = new URL(redirectUri).host;
        return sendHtml(res, 200, renderConsentPage({ csrf, redirectHost, scope }));
      }

      if (req.method === "POST") {
        let body;
        try {
          body = await readBodyObject(req);
        } catch (err) {
          return sendHtml(res, err?.status === 413 ? 413 : 400, "<p>Invalid request body.</p>");
        }

        const csrfCheck = verifyToken(String(body.csrf || ""), "csrf", mcpApiKey);
        if (!csrfCheck.valid) {
          return sendHtml(res, 400, "<p>Sesiune de autorizare expirată sau invalidă. Reia conectarea.</p>");
        }

        const p = csrfCheck.payload;
        if (String(body.decision || "") === "deny") {
          return redirectWithParams(res, p.redir, {
            error: "access_denied",
            state: p.state || undefined
          });
        }

        const providedKey = String(body.api_key || "").trim();
        if (!timingSafeEqualStr(providedKey, mcpApiKey)) {
          const freshCsrf = mintCsrfToken(
            {
              client_id: p.cid,
              redirect_uri: p.redir,
              state: p.state,
              scope: p.scope,
              code_challenge: p.cc,
              resource: p.res
            },
            mcpApiKey
          );
          const redirectHost = new URL(p.redir).host;
          return sendHtml(
            res,
            401,
            renderConsentPage({
              csrf: freshCsrf,
              redirectHost,
              scope: p.scope,
              errorMsg: "Cheie MCP invalidă. Încearcă din nou."
            })
          );
        }

        const code = mintAuthCode(
          {
            clientId: p.cid,
            redirectUri: p.redir,
            codeChallenge: p.cc,
            resource: p.res,
            scope: p.scope
          },
          mcpApiKey
        );
        return redirectWithParams(res, p.redir, {
          code,
          state: p.state || undefined
        });
      }

      res.setHeader("Allow", "GET, POST, OPTIONS");
      return sendHtml(res, 405, "<p>Method not allowed.</p>");
    }

    if (action === "token") {
      if (req.method !== "POST") {
        res.setHeader("Allow", "POST, OPTIONS");
        return res.status(405).json({ error: "invalid_request", error_description: "Use HTTP POST." });
      }
      let body;
      try {
        body = await readBodyObject(req);
      } catch (err) {
        return res.status(err?.status === 413 ? 413 : 400).json({
          error: "invalid_request",
          error_description: "Invalid request body."
        });
      }

      const basic = parseBasicAuth(req);
      const clientId = String(basic?.clientId || body.client_id || "").trim();
      const clientSecret = String(basic?.clientSecret || body.client_secret || "");

      if (clientSecret && !verifyClientSecret(clientId, clientSecret, mcpApiKey)) {
        return res.status(401).json({ error: "invalid_client", error_description: "Invalid client credentials." });
      }

      const grantType = String(body.grant_type || "").trim();

      if (grantType === "authorization_code") {
        const codeCheck = verifyToken(String(body.code || ""), "code", mcpApiKey);
        if (!codeCheck.valid) {
          return res.status(400).json({ error: "invalid_grant", error_description: "Invalid or expired authorization code." });
        }
        const cp = codeCheck.payload;
        if (clientId && cp.cid && clientId !== cp.cid) {
          return res.status(400).json({ error: "invalid_grant", error_description: "client_id mismatch." });
        }
        if (String(body.redirect_uri || "") !== cp.redir) {
          return res.status(400).json({ error: "invalid_grant", error_description: "redirect_uri mismatch." });
        }
        if (!verifyPkceS256(String(body.code_verifier || ""), cp.cc)) {
          return res.status(400).json({ error: "invalid_grant", error_description: "PKCE verification failed." });
        }

        const effectiveClientId = clientId || cp.cid;
        const accessToken = mintAccessToken({ clientId: effectiveClientId, resource: cp.res, scope: cp.scope }, mcpApiKey);
        const refreshToken = mintRefreshToken({ clientId: effectiveClientId, resource: cp.res, scope: cp.scope }, mcpApiKey);
        return res.status(200).json({
          access_token: accessToken,
          token_type: "Bearer",
          expires_in: 86400,
          refresh_token: refreshToken,
          scope: cp.scope || OAUTH_SCOPE
        });
      }

      if (grantType === "refresh_token") {
        const rtCheck = verifyToken(String(body.refresh_token || ""), "refresh", mcpApiKey);
        if (!rtCheck.valid) {
          return res.status(400).json({ error: "invalid_grant", error_description: "Invalid or expired refresh token." });
        }
        const rp = rtCheck.payload;
        if (clientId && rp.cid && clientId !== rp.cid) {
          return res.status(400).json({ error: "invalid_grant", error_description: "client_id mismatch." });
        }

        const effectiveClientId = clientId || rp.cid;
        const accessToken = mintAccessToken({ clientId: effectiveClientId, resource: rp.res, scope: rp.scope }, mcpApiKey);
        const refreshToken = mintRefreshToken({ clientId: effectiveClientId, resource: rp.res, scope: rp.scope }, mcpApiKey);
        return res.status(200).json({
          access_token: accessToken,
          token_type: "Bearer",
          expires_in: 86400,
          refresh_token: refreshToken,
          scope: rp.scope || OAUTH_SCOPE
        });
      }

      return res.status(400).json({
        error: "unsupported_grant_type",
        error_description: "Supported grant types: authorization_code, refresh_token."
      });
    }

    return res.status(404).json({ error: "not_found", error_description: "Unknown OAuth endpoint." });
  };
}

const handler = createOAuthHandler();
module.exports = handler;
module.exports.createOAuthHandler = createOAuthHandler;
