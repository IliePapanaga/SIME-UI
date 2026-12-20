#!/usr/bin/env node
const readline = require("readline");
const { createMcpDispatcher } = require("../lib/mcp-core");

function readStdioAuth(env = process.env) {
  const username = String(env.SIME_USERNAME || "").trim();
  const password = String(env.SIME_PASSWORD || "");
  if (!username || !password) {
    return null;
  }
  return {
    username,
    password,
    userType: Number(env.SIME_USER_TYPE) === 1 ? 1 : 2,
    studentId: String(env.SIME_STUDENT_ID || "").trim()
  };
}

function startStdioServer(options = {}) {
  const input = options.input || process.stdin;
  const output = options.output || process.stdout;
  const dispatcher = options.dispatcher || createMcpDispatcher();
  const auth = options.auth !== undefined ? options.auth : readStdioAuth(options.env || process.env);

  if (!auth) {
    process.stderr.write(
      "agenda-sime MCP stdio error: set SIME_USERNAME and SIME_PASSWORD environment variables.\n"
    );
    if (!options.input) process.exit(1);
    return null;
  }

  const rl = readline.createInterface({ input, crlfDelay: Infinity });
  let chain = Promise.resolve();

  rl.on("line", (line) => {
    const trimmed = line.trim();
    if (!trimmed) return;
    chain = chain.then(async () => {
      let payload;
      try {
        payload = JSON.parse(trimmed);
      } catch {
        output.write(
          JSON.stringify({
            jsonrpc: "2.0",
            id: null,
            error: { code: -32700, message: "Parse error" }
          }) + "\n"
        );
        return;
      }

      const response = await dispatcher.handleJsonRpcPayload(payload, auth);
      if (response !== null) {
        output.write(JSON.stringify(response) + "\n");
      }
    }).catch((err) => {
      process.stderr.write(`agenda-sime MCP stdio error: ${err?.message || err}\n`);
    });
  });

  rl.on("close", () => {
    chain.finally(() => {
      if (typeof options.onClose === "function") options.onClose();
    });
  });

  return { rl, getPending: () => chain };
}

if (require.main === module) {
  startStdioServer();
}

module.exports = { startStdioServer, readStdioAuth };
