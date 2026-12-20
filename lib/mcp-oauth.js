const crypto = require("crypto");

const OAUTH_SCOPE = "agenda:read";
const ALLOWED_STATIC_HOSTS = [
  "google.com",
  "claude.ai",
  "chatgpt.com",
  "openai.com"
];

function normalizeKey(mcpApiKey) {
  return String(mcpApiKey || "").trim();
}

function deriveOAuthKey(mcpApiKey) {
  const key = normalizeKey(mcpApiKey);
  if (!key) return null;
  return crypto.createHmac("sha256", key).update("agenda-sime-oauth-v1").digest();
}

function timingSafeEqualStr(a, b) {
  if (!a || !b) return false;
  const hashA = crypto.createHash("sha256").update(String(a)).digest();
  const hashB = crypto.createHash("sha256").update(String(b)).digest();
  return crypto.timingSafeEqual(hashA, hashB);
}

function signToken(payload, mcpApiKey) {
  const derived = deriveOAuthKey(mcpApiKey);
  if (!derived) {
    throw new Error("MCP_API_KEY is required to sign OAuth tokens.");
  }
  const body = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  const signingInput = `v1.${body}`;
  const sig = crypto.createHmac("sha256", derived).update(signingInput).digest("base64url");
  return `${signingInput}.${sig}`;
}

function verifyToken(token, expectedType, mcpApiKey, nowSec = Math.floor(Date.now() / 1000)) {
  const derived = deriveOAuthKey(mcpApiKey);
  if (!derived) return { valid: false, reason: "missing_server_key" };
  if (typeof token !== "string" || !token) return { valid: false, reason: "missing_token" };

  const parts = token.split(".");
  if (parts.length !== 3 || parts[0] !== "v1" || !parts[1] || !parts[2]) {
    return { valid: false, reason: "malformed_token" };
  }

  const signingInput = `${parts[0]}.${parts[1]}`;
  const expectedSig = crypto.createHmac("sha256", derived).update(signingInput).digest("base64url");
  if (!timingSafeEqualStr(parts[2], expectedSig)) {
    return { valid: false, reason: "invalid_signature" };
  }

  let payload;
  try {
    payload = JSON.parse(Buffer.from(parts[1], "base64url").toString("utf8"));
  } catch {
    return { valid: false, reason: "invalid_payload" };
  }

  if (!payload || typeof payload !== "object") {
    return { valid: false, reason: "invalid_payload" };
  }
  if (expectedType && payload.typ !== expectedType) {
    return { valid: false, reason: "wrong_token_type" };
  }
  if (payload.exp != null && (!Number.isFinite(Number(payload.exp)) || Number(payload.exp) <= nowSec)) {
    return { valid: false, reason: "token_expired" };
  }

  return { valid: true, payload };
}

function verifyPkceS256(codeVerifier, codeChallenge) {
  if (typeof codeVerifier !== "string" || codeVerifier.length < 16 || codeVerifier.length > 128) {
    return false;
  }
  if (typeof codeChallenge !== "string" || !codeChallenge) {
    return false;
  }
  const computed = crypto.createHash("sha256").update(codeVerifier, "ascii").digest("base64url");
  return timingSafeEqualStr(computed, codeChallenge);
}

function isAllowedStaticHost(hostname) {
  const host = String(hostname || "").toLowerCase();
  if (!host) return false;
  if (host.endsWith(".googleusercontent.com")) return true;
  return ALLOWED_STATIC_HOSTS.some((base) => host === base || host.endsWith(`.${base}`));
}

function isAllowedRedirectUri(uriStr, allowAnyHttps = false) {
  if (typeof uriStr !== "string" || !uriStr.trim()) return false;
  let parsed;
  try {
    parsed = new URL(uriStr);
  } catch {
    return false;
  }
  if (parsed.hash) return false;
  const proto = parsed.protocol.toLowerCase();
  const host = parsed.hostname.toLowerCase();
  if (!host) return false;

  if (proto === "http:") {
    return host === "localhost" || host === "127.0.0.1";
  }
  if (proto === "https:") {
    return allowAnyHttps ? true : isAllowedStaticHost(host);
  }
  return false;
}

function deriveClientSecret(clientId, mcpApiKey) {
  const derived = deriveOAuthKey(mcpApiKey);
  if (!derived) throw new Error("MCP_API_KEY is required.");
  return crypto.createHmac("sha256", derived).update(`secret:${clientId}`).digest("base64url");
}

function registerClient(metadata = {}, mcpApiKey) {
  const redirectUris = metadata.redirect_uris;
  if (!Array.isArray(redirectUris) || redirectUris.length === 0 || redirectUris.length > 10) {
    throw new Error("redirect_uris must be a non-empty array (max 10 URIs).");
  }
  const cleanedUris = [];
  for (const uri of redirectUris) {
    if (!isAllowedRedirectUri(uri, true)) {
      throw new Error(`Invalid redirect_uri: ${String(uri)}`);
    }
    cleanedUris.push(String(uri));
  }

  const allowedMethods = ["none", "client_secret_post", "client_secret_basic"];
  const requestedMethod = String(metadata.token_endpoint_auth_method || "client_secret_post").trim();
  const authMethod = allowedMethods.includes(requestedMethod) ? requestedMethod : "client_secret_post";
  const clientName = String(metadata.client_name || "MCP Client").trim().slice(0, 64);
  const iat = Math.floor(Date.now() / 1000);

  const clientId = "dcr_" + signToken(
    {
      typ: "client",
      r: cleanedUris,
      a: authMethod,
      n: clientName,
      iat
    },
    mcpApiKey
  );

  const result = {
    client_id: clientId,
    client_id_issued_at: iat,
    redirect_uris: cleanedUris,
    grant_types: ["authorization_code", "refresh_token"],
    response_types: ["code"],
    token_endpoint_auth_method: authMethod,
    client_name: clientName
  };

  if (authMethod !== "none") {
    result.client_secret = deriveClientSecret(clientId, mcpApiKey);
    result.client_secret_expires_at = 0;
  }

  return result;
}

function verifyClientRedirect(clientId, redirectUri, mcpApiKey) {
  const cid = String(clientId || "").trim();
  if (!cid || !redirectUri) return false;
  if (cid.startsWith("dcr_")) {
    const verified = verifyToken(cid.slice(4), "client", mcpApiKey);
    if (!verified.valid) return false;
    return Array.isArray(verified.payload.r) && verified.payload.r.includes(redirectUri);
  }
  return isAllowedRedirectUri(redirectUri, false);
}

function verifyClientSecret(clientId, clientSecret, mcpApiKey) {
  const cid = String(clientId || "").trim();
  if (!cid || !clientSecret) return false;
  if (cid.startsWith("dcr_")) {
    const verified = verifyToken(cid.slice(4), "client", mcpApiKey);
    if (!verified.valid) return false;
    const expected = deriveClientSecret(cid, mcpApiKey);
    return timingSafeEqualStr(clientSecret, expected) || timingSafeEqualStr(clientSecret, normalizeKey(mcpApiKey));
  }
  return timingSafeEqualStr(clientSecret, normalizeKey(mcpApiKey));
}

function mintAuthCode({ clientId, redirectUri, codeChallenge, resource, scope }, mcpApiKey, ttlSec = 300) {
  const now = Math.floor(Date.now() / 1000);
  return signToken(
    {
      typ: "code",
      cid: String(clientId || ""),
      redir: String(redirectUri || ""),
      cc: String(codeChallenge || ""),
      res: resource ? String(resource) : "",
      scope: String(scope || OAUTH_SCOPE),
      iat: now,
      exp: now + ttlSec,
      jti: crypto.randomBytes(8).toString("base64url")
    },
    mcpApiKey
  );
}

function mintAccessToken({ clientId, resource, scope }, mcpApiKey, ttlSec = 86400) {
  const now = Math.floor(Date.now() / 1000);
  return signToken(
    {
      typ: "access",
      cid: String(clientId || ""),
      res: resource ? String(resource) : "",
      scope: String(scope || OAUTH_SCOPE),
      iat: now,
      exp: now + ttlSec,
      jti: crypto.randomBytes(8).toString("base64url")
    },
    mcpApiKey
  );
}

function mintRefreshToken({ clientId, resource, scope }, mcpApiKey, ttlSec = 2592000) {
  const now = Math.floor(Date.now() / 1000);
  return signToken(
    {
      typ: "refresh",
      cid: String(clientId || ""),
      res: resource ? String(resource) : "",
      scope: String(scope || OAUTH_SCOPE),
      iat: now,
      exp: now + ttlSec,
      jti: crypto.randomBytes(8).toString("base64url")
    },
    mcpApiKey
  );
}

function mintCsrfToken(fields, mcpApiKey, ttlSec = 600) {
  const now = Math.floor(Date.now() / 1000);
  return signToken(
    {
      typ: "csrf",
      cid: String(fields.client_id || ""),
      redir: String(fields.redirect_uri || ""),
      state: fields.state != null ? String(fields.state) : "",
      scope: String(fields.scope || OAUTH_SCOPE),
      cc: String(fields.code_challenge || ""),
      res: fields.resource ? String(fields.resource) : "",
      iat: now,
      exp: now + ttlSec
    },
    mcpApiKey
  );
}

function verifyAccessToken(token, mcpApiKey, nowSec) {
  return verifyToken(token, "access", mcpApiKey, nowSec);
}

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

function getRequestOrigin(req) {
  const rawHost = getHeader(req, "x-forwarded-host") || getHeader(req, "host");
  const host = rawHost.split(",")[0].trim();
  if (!host) return "";
  const rawProto = getHeader(req, "x-forwarded-proto").split(",")[0].trim().toLowerCase();
  const isLocal = host.startsWith("localhost") || host.startsWith("127.0.0.1");
  const proto = rawProto === "http" || rawProto === "https" ? rawProto : (isLocal ? "http" : "https");
  return `${proto}://${host}`;
}

module.exports = {
  OAUTH_SCOPE,
  deriveOAuthKey,
  timingSafeEqualStr,
  signToken,
  verifyToken,
  verifyPkceS256,
  isAllowedRedirectUri,
  registerClient,
  verifyClientRedirect,
  verifyClientSecret,
  mintAuthCode,
  mintAccessToken,
  mintRefreshToken,
  mintCsrfToken,
  verifyAccessToken,
  getRequestOrigin
};
