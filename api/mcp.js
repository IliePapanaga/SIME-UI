const crypto = require("crypto");
const { createMcpDispatcher, SUPPORTED_PROTOCOL_VERSIONS, DEFAULT_PROTOCOL_VERSION } = require("../lib/mcp-core");
const { verifyAccessToken, getRequestOrigin } = require("../lib/mcp-oauth");

const MAX_BODY_BYTES = 1_048_576; // 1 MB
const defaultDispatcher = createMcpDispatcher();

function getHeader(req, name) {
  const lower = name.toLowerCase();
  const headers = req.headers || {};
  for (const [k, v] of Object.entries(headers)) {
    if (k.toLowerCase() === lower) {
      return Array.isArray(v) ? String(v[0] || "") : String(v ?? "");
    }
  }
  return "";
}

function timingSafeMatch(provided, expected) {
  if (!provided || !expected) return false;
  const a = crypto.createHash("sha256").update(String(provided)).digest();
  const b = crypto.createHash("sha256").update(String(expected)).digest();
  return crypto.timingSafeEqual(a, b);
}

function extractApiToken(req) {
  const authHeader = getHeader(req, "authorization").trim();
  if (/^bearer\s+/i.test(authHeader)) {
    return authHeader.replace(/^bearer\s+/i, "").trim();
  }
  return getHeader(req, "x-api-key").trim();
}

function resolveRequestAuth(req, env = process.env) {
  const serverKey = String(env.MCP_API_KEY || "").trim();
  const envUser = String(env.SIME_USERNAME || "").trim();
  const envPass = String(env.SIME_PASSWORD || "");
  const envType = Number(env.SIME_USER_TYPE) === 1 ? 1 : 2;
  const envStudentId = String(env.SIME_STUDENT_ID || "").trim();

  const hdrUser = getHeader(req, "x-sime-username").trim();
  const hdrPass = getHeader(req, "x-sime-password");
  const hdrTypeRaw = getHeader(req, "x-sime-user-type").trim();
  const hdrStudentId = getHeader(req, "x-sime-student-id").trim();

  const hasPartialHeaderCreds = (hdrUser && !hdrPass) || (!hdrUser && hdrPass);
  if (hasPartialHeaderCreds) {
    return { ok: false, status: 401, error: "Provide both X-Sime-Username and X-Sime-Password headers." };
  }

  if (serverKey) {
    const provided = extractApiToken(req);
    const isValidApiKey = timingSafeMatch(provided, serverKey);
    const isValidOAuthToken = !isValidApiKey && verifyAccessToken(provided, serverKey).valid;
    if (!isValidApiKey && !isValidOAuthToken) {
      return {
        ok: false,
        status: 401,
        error: "Unauthorized. Provide a valid Authorization: Bearer <token> header."
      };
    }

    if (hdrUser && hdrPass) {
      return {
        ok: true,
        auth: {
          username: hdrUser,
          password: hdrPass,
          userType: hdrTypeRaw ? (Number(hdrTypeRaw) === 1 ? 1 : 2) : 2,
          studentId: hdrStudentId || ""
        }
      };
    }

    if (envUser && envPass) {
      return {
        ok: true,
        auth: {
          username: envUser,
          password: envPass,
          userType: envType,
          studentId: hdrStudentId || envStudentId
        }
      };
    }

    return {
      ok: false,
      status: 500,
      error: "Server is missing SIME_USERNAME / SIME_PASSWORD environment variables (and no X-Sime-* headers were supplied)."
    };
  }

  // Fail-closed: never fall back to env-stored SIME credentials without MCP_API_KEY
  if (hdrUser && hdrPass) {
    return {
      ok: true,
      auth: {
        username: hdrUser,
        password: hdrPass,
        userType: hdrTypeRaw ? (Number(hdrTypeRaw) === 1 ? 1 : 2) : 2,
        studentId: hdrStudentId || ""
      }
    };
  }

  return {
    ok: false,
    status: 401,
    error: "Unauthorized. Configure MCP_API_KEY + SIME_USERNAME + SIME_PASSWORD on the server, or pass X-Sime-Username and X-Sime-Password headers."
  };
}

function setCorsHeaders(res) {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
  res.setHeader(
    "Access-Control-Allow-Headers",
    "Authorization, Content-Type, Accept, Mcp-Session-Id, MCP-Protocol-Version, X-Api-Key, X-Sime-Username, X-Sime-Password, X-Sime-User-Type, X-Sime-Student-Id"
  );
  res.setHeader("Access-Control-Expose-Headers", "Mcp-Session-Id, MCP-Protocol-Version");
}

async function readJsonBody(req) {
  if (req.body !== undefined && req.body !== null) {
    if (typeof req.body === "string") {
      if (Buffer.byteLength(req.body, "utf8") > MAX_BODY_BYTES) {
        const err = new Error("Payload too large");
        err.status = 413;
        throw err;
      }
      return req.body.trim() ? JSON.parse(req.body) : null;
    }
    if (Buffer.isBuffer(req.body)) {
      if (req.body.length > MAX_BODY_BYTES) {
        const err = new Error("Payload too large");
        err.status = 413;
        throw err;
      }
      const str = req.body.toString("utf8");
      return str.trim() ? JSON.parse(str) : null;
    }
    return req.body;
  }

  // Fallback for raw IncomingMessage streams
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
  const raw = Buffer.concat(chunks).toString("utf8");
  return raw.trim() ? JSON.parse(raw) : null;
}

function createHttpHandler(dispatcher = defaultDispatcher, envOverride = null) {
  return async function mcpHandler(req, res) {
    res.setHeader("Cache-Control", "no-store, max-age=0");
    setCorsHeaders(res);

    const requestedProto = getHeader(req, "mcp-protocol-version").trim();
    const protoVersion = SUPPORTED_PROTOCOL_VERSIONS.includes(requestedProto)
      ? requestedProto
      : DEFAULT_PROTOCOL_VERSION;
    res.setHeader("MCP-Protocol-Version", protoVersion);

    if (req.method === "OPTIONS") {
      return res.status(204).end();
    }

    if (req.method !== "POST") {
      res.setHeader("Allow", "POST, OPTIONS");
      return res.status(405).json({
        jsonrpc: "2.0",
        id: null,
        error: { code: -32000, message: "Method Not Allowed: use HTTP POST for this stateless MCP endpoint." }
      });
    }

    const authResult = resolveRequestAuth(req, envOverride || process.env);
    if (!authResult.ok) {
      if (authResult.status === 401) {
        const origin = getRequestOrigin(req);
        const wwwAuth = origin
          ? `Bearer realm="agenda-sime-mcp", resource_metadata="${origin}/.well-known/oauth-protected-resource/api/mcp"`
          : 'Bearer realm="agenda-sime-mcp"';
        res.setHeader("WWW-Authenticate", wwwAuth);
      }
      return res.status(authResult.status).json({
        jsonrpc: "2.0",
        id: null,
        error: { code: authResult.status === 401 ? -32001 : -32603, message: authResult.error }
      });
    }

    let payload;
    try {
      payload = await readJsonBody(req);
    } catch (err) {
      if (err?.status === 413) {
        return res.status(413).json({
          jsonrpc: "2.0",
          id: null,
          error: { code: -32700, message: "Payload too large." }
        });
      }
      return res.status(400).json({
        jsonrpc: "2.0",
        id: null,
        error: { code: -32700, message: "Parse error: invalid JSON body." }
      });
    }

    if (payload === null) {
      return res.status(400).json({
        jsonrpc: "2.0",
        id: null,
        error: { code: -32600, message: "Invalid Request: empty body." }
      });
    }

    const response = await dispatcher.handleJsonRpcPayload(payload, authResult.auth);
    if (response === null) {
      return res.status(202).end();
    }

    if (response && !Array.isArray(response) && response.result?.protocolVersion) {
      res.setHeader("MCP-Protocol-Version", response.result.protocolVersion);
    }
    res.setHeader("Content-Type", "application/json; charset=utf-8");
    return res.status(200).json(response);
  };
}

const handler = createHttpHandler(defaultDispatcher);
module.exports = handler;
module.exports.createHttpHandler = createHttpHandler;
module.exports.resolveRequestAuth = resolveRequestAuth;
