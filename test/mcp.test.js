const test = require("node:test");
const assert = require("node:assert/strict");
const { PassThrough } = require("node:stream");

const simeModule = require("../api/sime");
const crypto = require("node:crypto");
const { createMcpDispatcher, getTodayIsoInTz, getMondayOfIsoWeek, addDaysToIso } = require("../lib/mcp-core");
const { createHttpHandler, resolveRequestAuth } = require("../api/mcp");
const { createOAuthHandler } = require("../api/oauth");
const { startStdioServer } = require("../mcp/stdio");

function makeSampleSnapshot() {
  return {
    updatedAtMillis: 1_766_250_000_000,
    sessionId: "999999",
    profile: {
      fullName: "Popescu Andrei",
      shortName: "Popescu Andrei",
      initials: "PA",
      birthDate: "10.05.2009",
      permanentCode: "COD123",
      className: "11A",
      homeroomTeacher: "Prof. Diriginte",
      schoolName: "IPLT Spiru Haret",
      schoolAddress: "Chișinău",
      schoolPhone: "022-000-000",
      schoolWebsite: "https://example.md",
      schoolDirector: "Director Test"
    },
    studentOptions: [
      { id: "stu1", name: "Popescu Andrei", switchUrl: "https://agenda.sime.md/switch?user_eleve_id=stu1", isSelected: true },
      { id: "stu2", name: "Popescu Maria", switchUrl: "https://agenda.sime.md/switch?user_eleve_id=stu2", isSelected: false }
    ],
    presencePercent: 94,
    homeworkItems: [
      {
        id: "hw1",
        date: "21 decembrie 2026",
        subject: "Matematică",
        text: "Exercițiile 1-5 pag. 42"
      },
      {
        id: "hw2",
        date: "22.12.2026",
        subject: "Limba română",
        text: "Eseu argumentativ"
      }
    ],
    recentEvaluations: [
      { date: "18.12.2026", subject: "Matematică", grade: "10" }
    ],
    replacementsText: "Ora 4 mutată în sala 205",
    hasReplacements: true,
    sem1Grades: [
      {
        semester: 1,
        subject: "Matematică",
        rawEntries: ["8", "9", "10"],
        datedGrades: [
          { id: "g1", numericValue: 8, rawText: "8", dateDisplay: "10.12.2026", dateIso: "2026-12-10", periodNumber: 1, lessonId: "l1", detailUrl: "https://agenda.sime.md/secret-session=1" },
          { id: "g2", numericValue: 9, rawText: "9", dateDisplay: "14.12.2026", dateIso: "2026-12-14", periodNumber: 2, lessonId: "l2", detailUrl: "https://agenda.sime.md/secret-session=2" },
          { id: "g3", numericValue: 10, rawText: "10", dateDisplay: "18.12.2026", dateIso: "2026-12-18", periodNumber: 1, lessonId: "l3", detailUrl: "https://agenda.sime.md/secret-session=3" }
        ],
        numericGrades: [8, 9, 10],
        qualifiers: [],
        teza: 9,
        tezaRaw: "9",
        officialAverage: "9.00",
        liveAverage: 9.0
      },
      {
        semester: 1,
        subject: "Informatică",
        rawEntries: ["9", "10", "10"],
        datedGrades: [],
        numericGrades: [9, 10, 10],
        qualifiers: [],
        teza: null,
        tezaRaw: null,
        officialAverage: "9.66",
        liveAverage: 9.66
      },
      {
        semester: 1,
        subject: "Dezvoltare personală",
        rawEntries: ["10"],
        datedGrades: [],
        numericGrades: [10],
        qualifiers: [],
        teza: null,
        tezaRaw: null,
        officialAverage: null,
        liveAverage: null
      },
      {
        semester: 1,
        subject: "Educație fizică",
        rawEntries: ["FB", "B"],
        datedGrades: [],
        numericGrades: [],
        qualifiers: ["FB", "B"],
        teza: null,
        tezaRaw: null,
        officialAverage: null,
        liveAverage: null
      }
    ],
    sem2Grades: [],
    dailyAbsences: [
      { date: "17.12.2026", dateEpochDay: 20804, periodNumber: "1", subject: "Fizică", isMotivated: false, cumulativeCount: 2, monthTitle: "Decembrie" },
      { date: "17.12.2026", dateEpochDay: 20804, periodNumber: "2", subject: "Chimie", isMotivated: true, cumulativeCount: 3, monthTitle: "Decembrie" },
      { date: "10.12.2026", dateEpochDay: 20797, periodNumber: "3", subject: "Fizică", isMotivated: false, cumulativeCount: 1, monthTitle: "Decembrie" }
    ],
    subjectAbsences: [
      { subject: "Fizică", sem1Motivated: 0, sem1Unmotivated: 2, sem1Total: 2, sem2Motivated: 0, sem2Unmotivated: 0, sem2Total: 0 },
      { subject: "Chimie", sem1Motivated: 1, sem1Unmotivated: 0, sem1Total: 1, sem2Motivated: 0, sem2Unmotivated: 0, sem2Total: 0 }
    ],
    cumulativeAbsences: {
      sem1Motivated: 1,
      sem1Unmotivated: 2,
      sem1Total: 3,
      sem2Motivated: 0,
      sem2Unmotivated: 0,
      sem2Total: 0
    },
    messages: [
      { id: "m1", date: "19.12.2026", professor: "Prof. Ionescu", subject: "Matematică", text: "Aduceți culegerea la teză." },
      { id: "m2", date: "18.12.2026", professor: "Prof. Rusu", subject: "Fizică", text: "Laborator vineri." }
    ],
    teachers: [
      { subject: "Matematică", teacherName: "Prof. Ionescu" },
      { subject: "Fizică", teacherName: "Prof. Rusu" }
    ],
    scheduleEvents: [
      {
        id: "2026-12-18_1_Matematică",
        dateIso: "2026-12-18",
        dateDisplay: "18.12.2026",
        periodNumber: 1,
        startTime: "08:30",
        endTime: "09:15",
        subject: "Matematică",
        room: "201",
        teacher: "Prof. Ionescu",
        homeworkSnippet: "Probleme de recapitulare",
        badgeText: "10",
        numericGrade: 10,
        isAbsent: false,
        detailUrl: "https://agenda.sime.md/ords/r/agenda/main/lesson?p19_catalog_id=123:session=SECRET999"
      },
      {
        id: "2026-12-21_1_Matematică",
        dateIso: "2026-12-21",
        dateDisplay: "21.12.2026",
        periodNumber: 1,
        startTime: "08:30",
        endTime: "09:15",
        subject: "Matematică",
        room: "201",
        teacher: "Prof. Ionescu",
        homeworkSnippet: "Exercițiile 1-5 pag. 42",
        badgeText: null,
        numericGrade: null,
        isAbsent: false,
        detailUrl: "https://agenda.sime.md/ords/r/agenda/main/lesson?p19_catalog_id=456:session=SECRET999"
      },
      {
        id: "2026-12-21_2_Informatică",
        dateIso: "2026-12-21",
        dateDisplay: "21.12.2026",
        periodNumber: 2,
        startTime: "09:25",
        endTime: "10:10",
        subject: "Informatică",
        room: "305",
        teacher: "Prof. Rusu",
        homeworkSnippet: "Algoritmi grafuri",
        badgeText: null,
        numericGrade: null,
        isAbsent: false,
        detailUrl: "https://agenda.sime.md/ords/r/agenda/main/lesson?p19_catalog_id=789:session=SECRET999"
      }
    ]
  };
}

function createFakeEnv() {
  let syncCalls = 0;
  let detailCalls = 0;
  let lastSyncStudent = "";
  let now = 1_766_250_000_000;

  const base = simeModule._internal;
  const fakeSime = {
    ...base,
    async handleSync(params) {
      syncCalls++;
      lastSyncStudent = params.selectedStudentId || "stu1";
      const snap = makeSampleSnapshot();
      if (lastSyncStudent === "stu2") {
        snap.profile.fullName = "Popescu Maria";
        snap.studentOptions[0].isSelected = false;
        snap.studentOptions[1].isSelected = true;
      }
      return {
        snapshot: snap,
        sessionToken: { cookie: "ORA_WWV=FAKE", mainPageUrl: "https://agenda.sime.md/main-page", sessionId: "999999", selectedStudentId: lastSyncStudent }
      };
    },
    async handleLessonDetail(params) {
      detailCalls++;
      return {
        detail: {
          subject: params.subject,
          periodNumber: params.periodNumber,
          date: params.dateIso,
          topic: "Derivate și aplicații",
          teacherMessage: "Pregătiți testul",
          evaluation: null,
          homework: "Exercițiile 1-5 pag. 42 complet",
          homeworkDueDate: "21.12.2026",
          homeworkCreatedDate: "18.12.2026",
          isSummative: false,
          isTeza: true,
          meetingLink: "https://meet.example.com/abc"
        },
        sessionToken: { ...params.sessionToken, cookie: "ORA_WWV=FAKE2" }
      };
    }
  };

  const dispatcher = createMcpDispatcher(fakeSime, {
    nowFn: () => now,
    todayIsoFn: () => "2026-12-20",
    snapshotTtlMs: 180_000,
    detailTtlMs: 300_000
  });

  return {
    dispatcher,
    getSyncCalls: () => syncCalls,
    getDetailCalls: () => detailCalls,
    getLastSyncStudent: () => lastSyncStudent,
    advanceTime: (ms) => { now += ms; }
  };
}

function createMockRes() {
  const headers = new Map();
  return {
    statusCode: 200,
    body: undefined,
    ended: false,
    setHeader(k, v) { headers.set(k.toLowerCase(), v); },
    getHeader(k) { return headers.get(k.toLowerCase()); },
    status(code) { this.statusCode = code; return this; },
    json(data) { this.body = data; this.ended = true; return this; },
    send(data) { this.body = data; this.ended = true; return this; },
    end() { this.ended = true; return this; }
  };
}

const TEST_AUTH = { username: "elev_test", password: "super-secret-password", userType: 2, studentId: "" };

test("date helpers compute Moldova week boundaries accurately", () => {
  assert.equal(getMondayOfIsoWeek("2026-12-20"), "2026-12-14");
  assert.equal(addDaysToIso("2026-12-14", 6), "2026-12-20");
  assert.match(getTodayIsoInTz("Europe/Chisinau", new Date("2026-12-20T22:30:00Z")), /^2026-12-21$/);
});

test("fail-closed auth matrix prevents unauthenticated env credential access", () => {
  // Env credentials present, NO MCP_API_KEY -> MUST reject!
  const noKey = resolveRequestAuth(
    { headers: {} },
    { SIME_USERNAME: "u", SIME_PASSWORD: "p" }
  );
  assert.equal(noKey.ok, false);
  assert.equal(noKey.status, 401);

  // MCP_API_KEY set, missing token -> 401
  const missingToken = resolveRequestAuth(
    { headers: {} },
    { MCP_API_KEY: "secret123", SIME_USERNAME: "u", SIME_PASSWORD: "p" }
  );
  assert.equal(missingToken.ok, false);
  assert.equal(missingToken.status, 401);

  // MCP_API_KEY set, wrong token even with X-Sime-* headers -> 401
  const wrongToken = resolveRequestAuth(
    { headers: { authorization: "Bearer wrong", "x-sime-username": "a", "x-sime-password": "b" } },
    { MCP_API_KEY: "secret123", SIME_USERNAME: "u", SIME_PASSWORD: "p" }
  );
  assert.equal(wrongToken.ok, false);
  assert.equal(wrongToken.status, 401);

  // Valid Bearer token -> uses env creds
  const validBearer = resolveRequestAuth(
    { headers: { authorization: "Bearer secret123" } },
    { MCP_API_KEY: "secret123", SIME_USERNAME: "u", SIME_PASSWORD: "p", SIME_USER_TYPE: "1", SIME_STUDENT_ID: "s9" }
  );
  assert.equal(validBearer.ok, true);
  assert.deepEqual(validBearer.auth, { username: "u", password: "p", userType: 1, studentId: "s9" });

  // Valid X-Api-Key + header credential override
  const validOverride = resolveRequestAuth(
    { headers: { "x-api-key": "secret123", "x-sime-username": "hu", "x-sime-password": "hp", "x-sime-user-type": "2" } },
    { MCP_API_KEY: "secret123", SIME_USERNAME: "u", SIME_PASSWORD: "p" }
  );
  assert.equal(validOverride.ok, true);
  assert.equal(validOverride.auth.username, "hu");

  // No MCP_API_KEY, explicit header creds -> allowed statelessly
  const headerOnly = resolveRequestAuth(
    { headers: { "x-sime-username": "hu", "x-sime-password": "hp" } },
    {}
  );
  assert.equal(headerOnly.ok, true);
  assert.equal(headerOnly.auth.username, "hu");

  // Partial header creds -> 401
  const partial = resolveRequestAuth(
    { headers: { "x-sime-username": "hu" } },
    {}
  );
  assert.equal(partial.ok, false);
  assert.equal(partial.status, 401);
});

test("MCP initialize, notifications, ping, tools/list, and resources/list work", async () => {
  const { dispatcher } = createFakeEnv();

  const initRes = await dispatcher.handleJsonRpcPayload({
    jsonrpc: "2.0",
    id: 1,
    method: "initialize",
    params: { protocolVersion: "2025-06-18", clientInfo: { name: "test", version: "1.0" }, capabilities: {} }
  }, TEST_AUTH);
  assert.equal(initRes.result.protocolVersion, "2025-06-18");
  assert.equal(initRes.result.serverInfo.name, "agenda-sime");

  const notifRes = await dispatcher.handleJsonRpcPayload({
    jsonrpc: "2.0",
    method: "notifications/initialized"
  }, TEST_AUTH);
  assert.equal(notifRes, null);

  const pingRes = await dispatcher.handleJsonRpcPayload({ jsonrpc: "2.0", id: 2, method: "ping" }, TEST_AUTH);
  assert.deepEqual(pingRes.result, {});

  const listRes = await dispatcher.handleJsonRpcPayload({ jsonrpc: "2.0", id: 3, method: "tools/list" }, TEST_AUTH);
  assert.equal(listRes.result.tools.length, 11);
  assert.ok(listRes.result.tools.every((t) => t.annotations?.readOnlyHint === true));

  const resList = await dispatcher.handleJsonRpcPayload({ jsonrpc: "2.0", id: 4, method: "resources/list" }, TEST_AUTH);
  assert.equal(resList.result.resources.length, 6);
});

test("tools return accurate Moldovan GPA, redacted URLs, caching, and search results", async () => {
  const env = createFakeEnv();
  const callTool = async (name, args = {}) => {
    const r = await env.dispatcher.handleJsonRpcPayload({
      jsonrpc: "2.0",
      id: 10,
      method: "tools/call",
      params: { name, arguments: args }
    }, TEST_AUTH);
    assert.equal(r.result.isError, false, `Tool ${name} returned error: ${r.result.content[0].text}`);
    return JSON.parse(r.result.content[0].text);
  };

  // Overview loads snapshot once and finds next school day (2026-12-21)
  const overview = await callTool("get_overview");
  assert.equal(overview.cached, false);
  assert.equal(env.getSyncCalls(), 1);
  assert.equal(overview.nextSchoolDay.dateIso, "2026-12-21");
  assert.equal(overview.gpa.sem1, 9.33); // (9.00 + 9.66) / 2 = 9.33; Dezvoltare personala excluded!
  assert.equal(overview.replacements.hasReplacements, true);
  assert.ok(!JSON.stringify(overview).includes("SECRET999"));

  // Second call hits cache
  const grades = await callTool("get_grades", { semester: "1" });
  assert.equal(grades.cached, true);
  assert.equal(env.getSyncCalls(), 1);
  assert.equal(grades.sem1.overallAverage, 9.33);
  const pe = grades.sem1.subjects.find((s) => s.subject === "Educație fizică");
  assert.equal(pe.evaluationType, "qualifier");
  assert.equal(pe.qualifierSummary, "Foarte bine"); // avg(4,3)=3.5 -> round=4 -> Foarte bine

  // Diacritic-insensitive schedule lookup & detailUrl redaction
  const sched = await callTool("get_schedule", { date: "tomorrow", subject: "matematica" });
  assert.equal(sched.lessons.length, 1);
  assert.equal(sched.lessons[0].hasDetails, true);
  assert.ok(!("detailUrl" in sched.lessons[0]));

  // Lesson detail fetches once and caches
  const detail1 = await callTool("get_lesson_detail", { date: "2026-12-21", subject: "matematica" });
  assert.equal(detail1.cached, false);
  assert.equal(detail1.detail.isTeza, true);
  assert.equal(env.getDetailCalls(), 1);

  const detail2 = await callTool("get_lesson_detail", { date: "21.12.2026", subject: "Matematică" });
  assert.equal(detail2.cached, true);
  assert.equal(env.getDetailCalls(), 1);

  // Grade simulation & target average solver
  const sim = await callTool("simulate_grades", {
    subject: "matematica",
    semester: "1",
    addGrades: [10],
    targetAverage: 9.2
  });
  assert.equal(sim.current.liveAverage, 9);
  assert.equal(sim.simulated.liveAverage, 9.12); // ((8+9+10+10)/4 + 9)/2 = (9.25 + 9)/2 = 9.125 -> truncated 9.12
  assert.equal(sim.goal.possible, true);
  assert.equal(sim.goal.minSingleGrade, 10);

  // Merged & deduplicated homework
  const hw = await callTool("get_homework");
  const mathHw = hw.items.filter((i) => i.subject === "Matematică");
  assert.equal(mathHw.length, 1);
  assert.equal(mathHw[0].source, "both");
  assert.equal(mathHw[0].periodNumber, 1);

  // Absences filtering, grouping, and sorting
  const absGrouped = await callTool("get_absences", { groupByDay: true, sort: "most_per_day" });
  assert.equal(absGrouped.groups[0].date, "17.12.2026");
  assert.equal(absGrouped.groups[0].totalCount, 2);

  const absUnmot = await callTool("get_absences", { filter: "unmotivated" });
  assert.equal(absUnmot.totalDailyMatches, 2);

  // Messages filter
  const msgs = await callTool("get_messages", { query: "teza" });
  assert.equal(msgs.totalMatches, 1);

  // Cross-entity diacritic-insensitive search
  const search = await callTool("search_agenda", { query: "fizica" });
  assert.equal(search.counts.messages, 1);
  assert.equal(search.counts.absences, 2);
  assert.equal(search.counts.teachers, 1);

  // Parent multi-student scoping keeps separate cache entries
  const stu2 = await callTool("get_profile_and_teachers", { studentId: "stu2" });
  assert.equal(stu2.profile.fullName, "Popescu Maria");
  assert.equal(env.getSyncCalls(), 2);

  // Cache expires cleanly after TTL and forceRefresh bypasses cache
  env.advanceTime(181_000);
  const refreshed = await callTool("get_overview");
  assert.equal(refreshed.cached, false);
  assert.equal(env.getSyncCalls(), 3);

  const forced = await callTool("get_overview", { forceRefresh: true });
  assert.equal(forced.cached, false);
  assert.equal(env.getSyncCalls(), 4);

  // Resource read works
  const readRes = await env.dispatcher.handleJsonRpcPayload({
    jsonrpc: "2.0",
    id: 99,
    method: "resources/read",
    params: { uri: "agenda://grades" }
  }, TEST_AUTH);
  const parsedGrades = JSON.parse(readRes.result.contents[0].text);
  assert.equal(parsedGrades.sem1.overallAverage, 9.33);

  // Unknown tool returns JSON-RPC -32602
  const unknown = await env.dispatcher.handleJsonRpcPayload({
    jsonrpc: "2.0",
    id: 100,
    method: "tools/call",
    params: { name: "nonexistent", arguments: {} }
  }, TEST_AUTH);
  assert.equal(unknown.error.code, -32602);
});

test("HTTP handler enforces CORS, 405 on GET/DELETE, 401, 202 notification, and 200 JSON-RPC", async () => {
  const { dispatcher } = createFakeEnv();
  const handler = createHttpHandler(dispatcher, {
    MCP_API_KEY: "top-secret-key",
    SIME_USERNAME: "elev_test",
    SIME_PASSWORD: "pw"
  });

  // OPTIONS preflight
  const optRes = createMockRes();
  await handler({ method: "OPTIONS", headers: {} }, optRes);
  assert.equal(optRes.statusCode, 204);
  assert.equal(optRes.getHeader("access-control-allow-origin"), "*");

  // GET returns 405
  const getRes = createMockRes();
  await handler({ method: "GET", headers: {} }, getRes);
  assert.equal(getRes.statusCode, 405);
  assert.equal(getRes.getHeader("allow"), "POST, OPTIONS");

  // Unauthenticated POST returns 401
  const unauthRes = createMockRes();
  await handler({ method: "POST", headers: {}, body: { jsonrpc: "2.0", id: 1, method: "ping" } }, unauthRes);
  assert.equal(unauthRes.statusCode, 401);
  assert.ok(unauthRes.getHeader("www-authenticate"));

  // Authenticated notification returns 202 empty body
  const notifRes = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer top-secret-key" },
      body: { jsonrpc: "2.0", method: "notifications/initialized" }
    },
    notifRes
  );
  assert.equal(notifRes.statusCode, 202);
  assert.equal(notifRes.ended, true);

  // Authenticated initialize returns 200 + protocol header
  const initRes = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer top-secret-key" },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "initialize", params: { protocolVersion: "2025-03-26" } })
    },
    initRes
  );
  assert.equal(initRes.statusCode, 200);
  assert.equal(initRes.getHeader("mcp-protocol-version"), "2025-03-26");
  assert.equal(initRes.body.result.serverInfo.name, "agenda-sime");

  // Invalid JSON returns 400 -32700
  const badJsonRes = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer top-secret-key" },
      body: "{bad json"
    },
    badJsonRes
  );
  assert.equal(badJsonRes.statusCode, 400);
  assert.equal(badJsonRes.body.error.code, -32700);
});

test("stdio server processes newline-delimited JSON-RPC without polluting stdout", async () => {
  const { dispatcher } = createFakeEnv();
  const input = new PassThrough();
  const output = new PassThrough();
  const lines = [];
  output.on("data", (chunk) => lines.push(chunk.toString("utf8")));

  const server = startStdioServer({ input, output, dispatcher, auth: TEST_AUTH });
  input.write(JSON.stringify({ jsonrpc: "2.0", id: 1, method: "ping" }) + "\r\n");
  input.write(JSON.stringify({ jsonrpc: "2.0", method: "notifications/initialized" }) + "\n");
  input.write(JSON.stringify({ jsonrpc: "2.0", id: 2, method: "tools/call", params: { name: "list_students", arguments: {} } }) + "\n");
  input.end();

  await new Promise((resolve) => server.rl.once("close", resolve));
  await server.getPending();

  const parsed = lines.join("").trim().split("\n").map((l) => JSON.parse(l));
  assert.equal(parsed.length, 2);
  assert.deepEqual(parsed[0].result, {});
  const studentsPayload = JSON.parse(parsed[1].result.content[0].text);
  assert.equal(studentsPayload.students.length, 2);
});

test("OAuth 2.1 discovery, DCR, PKCE S256 flow, refresh rotation, and MCP integration", async () => {
  const apiKey = "oauth-test-master-key";
  const oauthEnv = { MCP_API_KEY: apiKey, SIME_USERNAME: "elev_test", SIME_PASSWORD: "pw" };
  const oauth = createOAuthHandler(oauthEnv);
  const { dispatcher } = createFakeEnv();
  const mcp = createHttpHandler(dispatcher, oauthEnv);
  const hostHeaders = { host: "agendasime.vercel.app", "x-forwarded-proto": "https" };

  // Fail-closed when MCP_API_KEY is missing
  const disabledOAuth = createOAuthHandler({});
  const disRes = createMockRes();
  await disabledOAuth(
    { method: "POST", url: "/oauth/register", headers: hostHeaders, body: { redirect_uris: ["https://vertexaisearch.cloud.google.com/oauth-redirect"] } },
    disRes
  );
  assert.equal(disRes.statusCode, 503);

  // Protected Resource Metadata (/api/mcp and /mcp)
  const prmApi = createMockRes();
  await oauth({ method: "GET", url: "/.well-known/oauth-protected-resource/api/mcp", headers: hostHeaders }, prmApi);
  assert.equal(prmApi.statusCode, 200);
  assert.equal(prmApi.body.resource, "https://agendasime.vercel.app/api/mcp");
  assert.deepEqual(prmApi.body.authorization_servers, ["https://agendasime.vercel.app"]);

  const prmShort = createMockRes();
  await oauth({ method: "GET", url: "/.well-known/oauth-protected-resource/mcp", query: { action: "protected-resource", resourcePath: "mcp" }, headers: hostHeaders }, prmShort);
  assert.equal(prmShort.statusCode, 200);
  assert.equal(prmShort.body.resource, "https://agendasime.vercel.app/mcp");

  // Authorization Server Metadata
  const asm = createMockRes();
  await oauth({ method: "GET", url: "/.well-known/oauth-authorization-server", headers: hostHeaders }, asm);
  assert.equal(asm.statusCode, 200);
  assert.equal(asm.body.authorization_endpoint, "https://agendasime.vercel.app/oauth/authorize");
  assert.equal(asm.body.token_endpoint, "https://agendasime.vercel.app/oauth/token");
  assert.equal(asm.body.registration_endpoint, "https://agendasime.vercel.app/oauth/register");
  assert.deepEqual(asm.body.code_challenge_methods_supported, ["S256"]);

  // DCR rejects javascript: and non-localhost http://
  const badReg = createMockRes();
  await oauth(
    { method: "POST", url: "/oauth/register", headers: hostHeaders, body: { redirect_uris: ["javascript:alert(1)"] } },
    badReg
  );
  assert.equal(badReg.statusCode, 400);

  const badHttpReg = createMockRes();
  await oauth(
    { method: "POST", url: "/oauth/register", headers: hostHeaders, body: { redirect_uris: ["http://evil.example/cb"] } },
    badHttpReg
  );
  assert.equal(badHttpReg.statusCode, 400);

  // DCR registers valid confidential client
  const redirectUri = "https://vertexaisearch.cloud.google.com/oauth-redirect";
  const regRes = createMockRes();
  await oauth(
    {
      method: "POST",
      url: "/oauth/register",
      headers: hostHeaders,
      body: { redirect_uris: [redirectUri], client_name: "Gemini Web", token_endpoint_auth_method: "client_secret_post" }
    },
    regRes
  );
  assert.equal(regRes.statusCode, 201);
  assert.ok(regRes.body.client_id.startsWith("dcr_"));
  assert.ok(regRes.body.client_secret);

  // PKCE S256 setup
  const codeVerifier = "verifier-string-that-is-at-least-43-characters-long-123456";
  const codeChallenge = crypto.createHash("sha256").update(codeVerifier, "ascii").digest("base64url");

  // GET /oauth/authorize renders HTML form with signed CSRF token
  const authGet = createMockRes();
  await oauth(
    {
      method: "GET",
      url: `/oauth/authorize?response_type=code&client_id=${encodeURIComponent(regRes.body.client_id)}&redirect_uri=${encodeURIComponent(redirectUri)}&state=xyz&code_challenge=${codeChallenge}&code_challenge_method=S256`,
      headers: hostHeaders
    },
    authGet
  );
  assert.equal(authGet.statusCode, 200);
  const csrfMatch = String(authGet.body).match(/name="csrf" value="([^"]+)"/);
  assert.ok(csrfMatch);
  const csrf = csrfMatch[1];

  // POST wrong MCP_API_KEY -> 401
  const authBad = createMockRes();
  await oauth(
    {
      method: "POST",
      url: "/oauth/authorize",
      headers: { ...hostHeaders, "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ csrf, api_key: "wrong-key", decision: "approve" }).toString()
    },
    authBad
  );
  assert.equal(authBad.statusCode, 401);
  assert.match(String(authBad.body), /Cheie MCP invalid/);

  // POST valid MCP_API_KEY -> 302 with code + state
  const authOk = createMockRes();
  await oauth(
    {
      method: "POST",
      url: "/oauth/authorize",
      headers: { ...hostHeaders, "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ csrf, api_key: apiKey, decision: "approve" }).toString()
    },
    authOk
  );
  assert.equal(authOk.statusCode, 302);
  const loc = new URL(authOk.getHeader("location"));
  assert.equal(loc.origin + loc.pathname, redirectUri);
  assert.equal(loc.searchParams.get("state"), "xyz");
  const code = loc.searchParams.get("code");
  assert.ok(code);

  // POST /oauth/token with wrong PKCE verifier -> 400
  const badTok = createMockRes();
  await oauth(
    {
      method: "POST",
      url: "/oauth/token",
      headers: { ...hostHeaders, "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        code,
        redirect_uri: redirectUri,
        client_id: regRes.body.client_id,
        client_secret: regRes.body.client_secret,
        code_verifier: "wrong-verifier-string-that-is-definitely-wrong-123"
      }).toString()
    },
    badTok
  );
  assert.equal(badTok.statusCode, 400);
  assert.equal(badTok.body.error, "invalid_grant");

  // POST /oauth/token with valid verifier -> 200 access_token + refresh_token
  const tokRes = createMockRes();
  await oauth(
    {
      method: "POST",
      url: "/oauth/token",
      headers: { ...hostHeaders, "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        code,
        redirect_uri: redirectUri,
        client_id: regRes.body.client_id,
        client_secret: regRes.body.client_secret,
        code_verifier: codeVerifier
      }).toString()
    },
    tokRes
  );
  assert.equal(tokRes.statusCode, 200);
  assert.equal(tokRes.body.token_type, "Bearer");
  assert.ok(tokRes.body.access_token);
  assert.ok(tokRes.body.refresh_token);

  // Refresh token rotation
  const refRes = createMockRes();
  await oauth(
    {
      method: "POST",
      url: "/oauth/token",
      headers: { ...hostHeaders, "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "refresh_token",
        refresh_token: tokRes.body.refresh_token,
        client_id: regRes.body.client_id,
        client_secret: regRes.body.client_secret
      }).toString()
    },
    refRes
  );
  assert.equal(refRes.statusCode, 200);
  assert.ok(refRes.body.access_token);
  assert.ok(refRes.body.refresh_token);

  // MCP endpoint accepts OAuth access_token
  const mcpOk = createMockRes();
  await mcp(
    {
      method: "POST",
      headers: { ...hostHeaders, authorization: `Bearer ${refRes.body.access_token}` },
      body: { jsonrpc: "2.0", id: 1, method: "ping" }
    },
    mcpOk
  );
  assert.equal(mcpOk.statusCode, 200);

  // MCP endpoint rejects refresh_token, auth code, and tampered token
  for (const badBearer of [refRes.body.refresh_token, code, `${refRes.body.access_token}x`]) {
    const r = createMockRes();
    await mcp(
      {
        method: "POST",
        headers: { ...hostHeaders, authorization: `Bearer ${badBearer}` },
        body: { jsonrpc: "2.0", id: 1, method: "ping" }
      },
      r
    );
    assert.equal(r.statusCode, 401);
    assert.match(r.getHeader("www-authenticate"), /resource_metadata="https:\/\/agendasime\.vercel\.app\/\.well-known\/oauth-protected-resource\/api\/mcp"/);
  }

  // Raw MCP_API_KEY still works
  const mcpRaw = createMockRes();
  await mcp(
    {
      method: "POST",
      headers: { ...hostHeaders, authorization: `Bearer ${apiKey}` },
      body: { jsonrpc: "2.0", id: 2, method: "ping" }
    },
    mcpRaw
  );
  assert.equal(mcpRaw.statusCode, 200);
});
