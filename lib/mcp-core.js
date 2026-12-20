const crypto = require("crypto");
const simeHandler = require("../api/sime");

const TIMEZONE = "Europe/Chisinau";
const SUPPORTED_PROTOCOL_VERSIONS = ["2025-06-18", "2025-03-26", "2024-11-05"];
const DEFAULT_PROTOCOL_VERSION = "2025-03-26";
const SERVER_INFO = {
  name: "agenda-sime",
  title: "Agenda SIME MCP",
  version: "1.3.2"
};
const SERVER_INSTRUCTIONS = [
  "Read-only MCP server for Moldova's school portal (agenda.sime.md).",
  "Provides timetable, homework, lesson details, grades, teze, GPA simulation, absences, teacher messages, teachers directory, and schedule replacements (orar, lecții, note, medie generală, teze, teme pentru acasă, absențe, mesaje de la profesori, înlocuiri, agenda școlară SIME).",
  "Start with get_overview for broad daily context, then call targeted tools (get_schedule, get_lesson_detail, get_grades, simulate_grades, get_homework, get_absences, get_messages, search_agenda).",
  `All relative dates (today/tomorrow/this week/azi/mâine) use timezone ${TIMEZONE}.`
].join(" ");

const DEFAULT_SNAPSHOT_TTL_MS = 180_000;
const DEFAULT_DETAIL_TTL_MS = 300_000;
const MAX_CACHE_ENTRIES = 20;

const QUALIFIER_KEYWORDS = [
  "educatie fizica",
  "educatie muzicala",
  "educatie plastica",
  "educatie tehnologica"
];

const ROMANIAN_MONTHS = {
  ianuarie: 1,
  ian: 1,
  februarie: 2,
  feb: 2,
  martie: 3,
  mar: 3,
  aprilie: 4,
  apr: 4,
  mai: 5,
  iunie: 6,
  iun: 6,
  iulie: 7,
  iul: 7,
  august: 8,
  aug: 8,
  septembrie: 9,
  sept: 9,
  sep: 9,
  octombrie: 10,
  oct: 10,
  noiembrie: 11,
  noiem: 11,
  nov: 11,
  decembrie: 12,
  dec: 12
};

const WEEKDAY_RO = {
  0: "Duminică",
  1: "Luni",
  2: "Marți",
  3: "Miercuri",
  4: "Joi",
  5: "Vineri",
  6: "Sâmbătă"
};

function getTodayIsoInTz(tz = TIMEZONE, now = new Date()) {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: tz,
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(now);
  const map = Object.fromEntries(parts.map((p) => [p.type, p.value]));
  return `${map.year}-${map.month}-${map.day}`;
}

function addDaysToIso(dateIso, days) {
  const d = new Date(`${dateIso}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

function getMondayOfIsoWeek(dateIso) {
  const d = new Date(`${dateIso}T12:00:00Z`);
  const day = d.getUTCDay();
  const diff = day === 0 ? -6 : 1 - day;
  d.setUTCDate(d.getUTCDate() + diff);
  return d.toISOString().slice(0, 10);
}

function getWeekdayNameRo(dateIso) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(String(dateIso || ""))) return "";
  const d = new Date(`${dateIso}T12:00:00Z`);
  return WEEKDAY_RO[d.getUTCDay()] || "";
}

function isValidIsoDate(val) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(String(val || ""))) return false;
  const d = new Date(`${val}T12:00:00Z`);
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === val;
}

function parseFlexibleDateToIso(raw, normalizeFn, todayIso) {
  const s = String(raw || "").trim();
  if (!s) return null;
  const norm = normalizeFn(s);
  if (norm === "today" || norm === "azi" || norm === "astazi") return todayIso;
  if (norm === "tomorrow" || norm === "maine") return addDaysToIso(todayIso, 1);
  if (norm === "yesterday" || norm === "ieri") return addDaysToIso(todayIso, -1);
  if (isValidIsoDate(s)) return s;

  const dotMatch = s.match(/^(\d{1,2})\.(\d{1,2})\.(\d{4})$/);
  if (dotMatch) {
    const candidate = `${dotMatch[3]}-${dotMatch[2].padStart(2, "0")}-${dotMatch[1].padStart(2, "0")}`;
    return isValidIsoDate(candidate) ? candidate : null;
  }

  const slashMatch = s.match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})$/);
  if (slashMatch) {
    const candidate = `${slashMatch[3]}-${slashMatch[2].padStart(2, "0")}-${slashMatch[1].padStart(2, "0")}`;
    return isValidIsoDate(candidate) ? candidate : null;
  }

  // Romanian textual dates, e.g. "12 ianuarie 2026" or "Luni, 12 ianuarie 2026"
  const tokens = norm.replace(/,/g, " ").replace(/\./g, " ").split(/\s+/).filter(Boolean);
  for (let i = 0; i < tokens.length - 1; i++) {
    const day = /^\d{1,2}$/.test(tokens[i]) ? parseInt(tokens[i], 10) : null;
    const month = ROMANIAN_MONTHS[tokens[i + 1]];
    if (day && month) {
      let year = tokens[i + 2] && /^\d{4}$/.test(tokens[i + 2]) ? parseInt(tokens[i + 2], 10) : null;
      if (!year) {
        year = parseInt(todayIso.slice(0, 4), 10);
      }
      const candidate = `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
      if (isValidIsoDate(candidate)) return candidate;
    }
  }
  return null;
}

function sha256Hex(parts) {
  return crypto.createHash("sha256").update(parts.join("\0")).digest("hex");
}

function setBoundedCache(map, key, value, maxEntries = MAX_CACHE_ENTRIES) {
  if (map.has(key)) map.delete(key);
  map.set(key, value);
  while (map.size > maxEntries) {
    const oldestKey = map.keys().next().value;
    map.delete(oldestKey);
  }
}

function parsePositiveInt(val, fallback, min = 1, max = 500) {
  if (val === undefined || val === null || val === "") return fallback;
  const n = Number(val);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, Math.trunc(n)));
}

function redactErrorMessage(err, secrets = []) {
  let msg = err?.message ? String(err.message) : "Unexpected error";
  for (const s of secrets) {
    if (s && s.length >= 3) {
      msg = msg.split(s).join("[redacted]");
    }
  }
  return msg;
}

const READ_ONLY_ANNOTATIONS = {
  readOnlyHint: true,
  destructiveHint: false,
  idempotentHint: true,
  openWorldHint: true
};

const COMMON_PROPS = {
  studentId: {
    type: "string",
    description: "Optional student ID (for parent accounts with multiple children). Overrides default student."
  },
  forceRefresh: {
    type: "boolean",
    description: "Bypass the short in-memory cache and re-fetch live data from agenda.sime.md."
  }
};

const TOOL_DEFINITIONS = [
  {
    name: "get_overview",
    description:
      "Get a concise live digest of the personal school agenda: profile, attendance %, GPA (sem1/sem2/active), today's and next school day's timetable, active homework, recent grades, replacements, and latest teacher messages (rezumat zilnic școală: profil, prezență, medie generală, orar azi/mâine, teme, note recente, mesaje).",
    inputSchema: {
      type: "object",
      properties: { ...COMMON_PROPS },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "get_schedule",
    description:
      "Get timetable lessons from the full-year SIME calendar. Defaults to the current week (Mon-Sun, Europe/Chisinau). Supports filtering by date ('today', 'tomorrow', 'yesterday', YYYY-MM-DD, DD.MM.YYYY), date range, weekOffset, subject, homework presence, or grades (orar școlar, lecții, ore azi/mâine/săptămâna aceasta, calendar școală).",
    inputSchema: {
      type: "object",
      properties: {
        date: { type: "string", description: "Single day: 'today', 'tomorrow', 'yesterday', YYYY-MM-DD, or DD.MM.YYYY." },
        startDate: { type: "string", description: "Range start (YYYY-MM-DD or DD.MM.YYYY)." },
        endDate: { type: "string", description: "Range end (YYYY-MM-DD or DD.MM.YYYY)." },
        weekOffset: { type: "integer", description: "Week offset from current week (0 = this week, 1 = next, -1 = previous)." },
        subject: { type: "string", description: "Case/diacritic-insensitive subject substring filter." },
        onlyWithHomework: { type: "boolean", description: "Only return lessons that have a homework snippet." },
        onlyWithGrades: { type: "boolean", description: "Only return lessons that have a grade/qualifier/absence badge." },
        limit: { type: "integer", description: "Max lessons to return (default 100, max 300)." },
        ...COMMON_PROPS
      },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "get_lesson_detail",
    description:
      "Fetch full details for a specific lesson directly from SIME: lesson topic, teacher message, evaluation, full homework text with due/created dates, summative/teza flags, and online meeting link (detalii lecție: subiect, temă pentru acasă, mesaj profesor, sumativă/teză, link online).",
    inputSchema: {
      type: "object",
      properties: {
        date: { type: "string", description: "Lesson date: 'today', 'tomorrow', 'yesterday', YYYY-MM-DD, or DD.MM.YYYY." },
        subject: { type: "string", description: "Subject name (diacritic-insensitive matching supported)." },
        periodNumber: { type: "integer", description: "Optional period number (1-10) when the same subject occurs twice in one day." },
        ...COMMON_PROPS
      },
      required: ["date", "subject"],
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "get_grades",
    description:
      "Get semester grades, qualifiers, teze, live averages (Moldovan truncation to 2 decimals), official averages, and overall GPA. Descriptor-only subjects (Dezvoltare personală, Educație pentru societate) are excluded from numeric GPA (note, medie pe disciplină, medie generală, ce medie am, reușita școlară, calificative, teze).",
    inputSchema: {
      type: "object",
      properties: {
        semester: {
          type: "string",
          enum: ["1", "2", "all"],
          description: "Semester filter: '1', '2', or 'all' (default)."
        },
        subject: { type: "string", description: "Optional case/diacritic-insensitive subject filter." },
        includeDates: { type: "boolean", description: "Include dated individual grade entries (default true)." },
        ...COMMON_PROPS
      },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "simulate_grades",
    description:
      "Simulate 'what-if' grade scenarios for a subject using Moldovan rounding/truncation rules (mean truncated to 2 decimals; with teza: (mean + teza) / 2 truncated to 2 decimals). Can also compute the minimum grade(s) needed to reach a targetAverage (simulare medie, ce notă îmi trebuie pentru media dorită, calcul medie cu teză).",
    inputSchema: {
      type: "object",
      properties: {
        subject: { type: "string", description: "Subject name (diacritic-insensitive match)." },
        semester: { type: "string", enum: ["1", "2"], description: "Semester (defaults to active/latest semester with grades)." },
        addGrades: {
          type: "array",
          items: { type: "integer", minimum: 1, maximum: 10 },
          description: "Hypothetical integer grades (1-10) to add."
        },
        simulatedTeza: {
          type: "integer",
          minimum: 1,
          maximum: 10,
          description: "Optional hypothetical teza grade (1-10)."
        },
        targetAverage: {
          type: "number",
          minimum: 1,
          maximum: 10,
          description: "Optional desired average (1-10) to calculate the minimum grade(s) needed."
        },
        ...COMMON_PROPS
      },
      required: ["subject"],
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "get_homework",
    description:
      "Get merged homework items from both the SIME dashboard homework list and calendar lesson snippets, deduplicated and sorted chronologically (teme pentru acasă, ce teme am, sarcini școlare).",
    inputSchema: {
      type: "object",
      properties: {
        subject: { type: "string", description: "Optional subject substring filter." },
        startDate: { type: "string", description: "Optional range start (YYYY-MM-DD or DD.MM.YYYY)." },
        endDate: { type: "string", description: "Optional range end (YYYY-MM-DD or DD.MM.YYYY)." },
        upcomingOnly: {
          type: "boolean",
          description: "For calendar snippets, only include dates >= today (default true). Dashboard active items are kept unless startDate/endDate is set."
        },
        limit: { type: "integer", description: "Max items to return (default 50, max 200)." },
        ...COMMON_PROPS
      },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "get_absences",
    description:
      "Get attendance percentage, cumulative absence counts (sem1/sem2 motivated/unmotivated/total), per-subject breakdown, and daily absence records with filtering, sorting, and optional day grouping (absențe motivate/nemotivate, prezență, câte absențe am).",
    inputSchema: {
      type: "object",
      properties: {
        filter: {
          type: "string",
          enum: ["all", "motivated", "unmotivated"],
          description: "Filter daily absences by status (default 'all')."
        },
        semester: {
          type: "string",
          enum: ["1", "2", "all"],
          description: "Semester scope for cumulative and by-subject stats (default 'all')."
        },
        subject: { type: "string", description: "Optional subject substring filter." },
        startDate: { type: "string", description: "Optional start date for daily absences (YYYY-MM-DD or DD.MM.YYYY)." },
        endDate: { type: "string", description: "Optional end date for daily absences (YYYY-MM-DD or DD.MM.YYYY)." },
        sort: {
          type: "string",
          enum: ["newest", "oldest", "most_per_day"],
          description: "Sort order for daily absences (default 'newest')."
        },
        groupByDay: { type: "boolean", description: "Group daily absences by date with motivated/unmotivated counts (default false)." },
        limit: { type: "integer", description: "Max daily absence entries/groups (default 100, max 300)." },
        ...COMMON_PROPS
      },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "get_messages",
    description: "Get teacher messages from SIME, optionally filtered by subject, professor name, or keyword (mesaje de la profesori, anunțuri școală).",
    inputSchema: {
      type: "object",
      properties: {
        subject: { type: "string", description: "Optional subject filter." },
        professor: { type: "string", description: "Optional professor name filter." },
        query: { type: "string", description: "Optional keyword search across text, subject, and professor." },
        limit: { type: "integer", description: "Max messages to return (default 30, max 200)." },
        ...COMMON_PROPS
      },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "get_profile_and_teachers",
    description:
      "Get student profile, school contact info, homeroom teacher, full subject-to-teacher directory, active schedule replacements, and available students (for parent accounts) (profil elev, diriginte, lista profesorilor, înlocuiri orar).",
    inputSchema: {
      type: "object",
      properties: { ...COMMON_PROPS },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "search_agenda",
    description:
      "Search across the entire agenda (diacritic-insensitive): schedule lessons/homework snippets, dashboard homework, grades/subjects, teacher messages, absences, and teachers (căutare globală în agenda școlară: orar, teme, note, mesaje, absențe, profesori).",
    inputSchema: {
      type: "object",
      properties: {
        query: { type: "string", description: "Search term (min 1 non-space character)." },
        limitPerCategory: { type: "integer", description: "Max hits per category (default 10, max 50)." },
        ...COMMON_PROPS
      },
      required: ["query"],
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  },
  {
    name: "list_students",
    description: "List student accounts accessible under this SIME login (useful for parent accounts with multiple children) (lista elevilor / copiilor din contul SIME).",
    inputSchema: {
      type: "object",
      properties: {
        forceRefresh: COMMON_PROPS.forceRefresh
      },
      additionalProperties: false
    },
    annotations: READ_ONLY_ANNOTATIONS
  }
];

const RESOURCE_DEFINITIONS = [
  {
    uri: "agenda://overview",
    name: "Agenda Overview",
    description: "Daily digest: profile, attendance, GPA, today & next school day schedule, homework, recent grades, replacements, latest messages.",
    mimeType: "application/json"
  },
  {
    uri: "agenda://profile",
    name: "Student Profile & Teachers",
    description: "Student profile, school metadata, teachers directory, replacements, and student options.",
    mimeType: "application/json"
  },
  {
    uri: "agenda://grades",
    name: "Grades & GPA",
    description: "Semester 1 & 2 grades, qualifiers, teze, live/official averages, and overall GPA.",
    mimeType: "application/json"
  },
  {
    uri: "agenda://homework",
    name: "Homework",
    description: "Merged dashboard and upcoming calendar homework items.",
    mimeType: "application/json"
  },
  {
    uri: "agenda://absences",
    name: "Absences",
    description: "Cumulative, per-subject, and daily absences with attendance percentage.",
    mimeType: "application/json"
  },
  {
    uri: "agenda://messages",
    name: "Teacher Messages",
    description: "Teacher messages from SIME.",
    mimeType: "application/json"
  }
];

function createMcpDispatcher(simeInternal = simeHandler._internal, options = {}) {
  const snapshotTtlMs = parsePositiveInt(
    options.snapshotTtlMs ?? process.env.MCP_CACHE_TTL_MS,
    DEFAULT_SNAPSHOT_TTL_MS,
    0,
    3_600_000
  );
  const detailTtlMs = parsePositiveInt(
    options.detailTtlMs ?? process.env.MCP_DETAIL_CACHE_TTL_MS,
    DEFAULT_DETAIL_TTL_MS,
    0,
    3_600_000
  );
  const nowFn = options.nowFn || (() => Date.now());
  const todayIsoFn = options.todayIsoFn || (() => getTodayIsoInTz(TIMEZONE, new Date(nowFn())));

  const snapshotCache = new Map();
  const detailCache = new Map();

  const {
    handleSync,
    handleLessonDetail,
    coalesceInflight,
    buildRequestCoalesceKey,
    normalizeSubject,
    canonicalQualifier,
    isDescriptorOnlySubject,
    truncateTo2,
    calculateSubjectAverage,
    parseDisplayDateToEpochDay,
    findMatchingLesson
  } = simeInternal;

  function matchesText(haystack, needle) {
    if (!needle) return true;
    return normalizeSubject(haystack).includes(normalizeSubject(needle));
  }

  function getEvaluationType(subject, allSemesterSubjects = []) {
    if (isDescriptorOnlySubject(subject.subject)) return "descriptor_only";
    if ((subject.numericGrades || []).length > 0 || subject.teza != null) return "numeric";
    if ((subject.qualifiers || []).length > 0) return "qualifier";
    const norm = normalizeSubject(subject.subject);
    if (QUALIFIER_KEYWORDS.some((k) => norm.includes(k))) return "qualifier";
    if (
      allSemesterSubjects.length > 0 &&
      allSemesterSubjects.some((s) => (s.qualifiers || []).length > 0) &&
      allSemesterSubjects.every((s) => (s.numericGrades || []).length === 0)
    ) {
      return "qualifier";
    }
    return "numeric";
  }

  function calculateQualifierSummary(qualifiers, officialAverage = null) {
    const scoreMap = {
      "Foarte bine": 4,
      Bine: 3,
      Suficient: 2,
      Insuficient: 1
    };
    const points = (qualifiers || [])
      .map((q) => scoreMap[canonicalQualifier(q)] || null)
      .filter((v) => v != null);
    if (points.length === 0) return officialAverage || null;
    const mean = Math.max(1, Math.min(4, Math.round(points.reduce((a, b) => a + b, 0) / points.length)));
    return ["", "Insuficient", "Suficient", "Bine", "Foarte bine"][mean];
  }

  function calculateOverallAverage(subjects) {
    const avgs = (subjects || [])
      .filter((s) => !isDescriptorOnlySubject(s.subject))
      .map((s) => calculateSubjectAverage(s.numericGrades || [], s.teza))
      .filter((v) => v != null);
    if (avgs.length === 0) return null;
    return truncateTo2(avgs.reduce((a, b) => a + b, 0) / avgs.length);
  }

  function inferActiveSemester(snapshot) {
    const hasSem2Data = (snapshot.sem2Grades || []).some(
      (s) => (s.numericGrades || []).length > 0 || (s.qualifiers || []).length > 0 || s.teza != null
    );
    return hasSem2Data ? 2 : 1;
  }

  function sanitizeLesson(ev) {
    return {
      dateIso: ev.dateIso,
      dateDisplay: ev.dateDisplay,
      weekday: getWeekdayNameRo(ev.dateIso),
      periodNumber: ev.periodNumber,
      startTime: ev.startTime,
      endTime: ev.endTime,
      subject: ev.subject,
      room: ev.room || null,
      teacher: ev.teacher || "",
      homeworkSnippet: ev.homeworkSnippet || null,
      badgeText: ev.badgeText || null,
      numericGrade: ev.numericGrade ?? null,
      isAbsent: Boolean(ev.isAbsent),
      hasDetails: Boolean(ev.detailUrl)
    };
  }

  function sanitizeStudentOptions(optionsList) {
    return (optionsList || []).map((o) => ({
      id: o.id,
      name: o.name,
      isSelected: Boolean(o.isSelected)
    }));
  }

  function formatSubjectGrade(sub, allSubjects, includeDates) {
    const evaluationType = getEvaluationType(sub, allSubjects);
    const base = {
      semester: sub.semester,
      subject: sub.subject,
      evaluationType,
      numericGrades: sub.numericGrades || [],
      qualifiers: sub.qualifiers || [],
      qualifierSummary:
        evaluationType === "qualifier"
          ? calculateQualifierSummary(sub.qualifiers, sub.officialAverage)
          : null,
      teza: sub.teza ?? null,
      officialAverage: sub.officialAverage || null,
      liveAverage:
        evaluationType === "descriptor_only"
          ? null
          : calculateSubjectAverage(sub.numericGrades || [], sub.teza)
    };
    if (includeDates) {
      base.datedGrades = (sub.datedGrades || []).map((g) => ({
        value: g.numericValue ?? g.rawText,
        rawText: g.rawText,
        dateDisplay: g.dateDisplay || null,
        dateIso: g.dateIso || null,
        periodNumber: g.periodNumber ?? null
      }));
    }
    return base;
  }

  function buildAuthKey(auth, targetStudentId) {
    return sha256Hex([
      String(auth.userType ?? 2),
      String(auth.username || "").trim().toLowerCase(),
      String(auth.password || ""),
      String(targetStudentId || "")
    ]);
  }

  async function getSnapshot(auth, opts = {}) {
    if (!auth || !auth.username || !auth.password) {
      throw new Error("Missing SIME credentials.");
    }
    const targetStudentId = String(opts.studentId || auth.studentId || "").trim();
    const forceRefresh = Boolean(opts.forceRefresh);
    const key = buildAuthKey(auth, targetStudentId);
    const now = nowFn();
    const cached = snapshotCache.get(key);

    if (!forceRefresh && cached && snapshotTtlMs > 0 && now - cached.fetchedAt < snapshotTtlMs) {
      return { snapshot: cached.snapshot, sessionToken: cached.sessionToken, cached: true, fetchedAt: cached.fetchedAt };
    }

    const params = {
      username: auth.username,
      password: auth.password,
      userType: Number(auth.userType) === 1 ? 1 : 2,
      selectedStudentId: targetStudentId || undefined,
      sessionToken: !forceRefresh && cached ? cached.sessionToken : undefined
    };

    const result = await coalesceInflight(buildRequestCoalesceKey("sync", params), () => handleSync(params));
    const entry = {
      snapshot: result.snapshot,
      sessionToken: result.sessionToken,
      fetchedAt: nowFn()
    };
    setBoundedCache(snapshotCache, key, entry);
    return { ...entry, cached: false };
  }

  function buildMergedHomework(snapshot, todayIso, opts = {}) {
    const startIso = opts.startDate ? parseFlexibleDateToIso(opts.startDate, normalizeSubject, todayIso) : null;
    const endIso = opts.endDate ? parseFlexibleDateToIso(opts.endDate, normalizeSubject, todayIso) : null;
    if (opts.startDate && !startIso) throw new Error(`Invalid startDate: ${opts.startDate}`);
    if (opts.endDate && !endIso) throw new Error(`Invalid endDate: ${opts.endDate}`);
    const upcomingOnly = opts.upcomingOnly !== false;
    const subjectFilter = opts.subject || "";

    const byKey = new Map();

    for (const item of snapshot.homeworkItems || []) {
      if (subjectFilter && !matchesText(item.subject, subjectFilter)) continue;
      const dateIso = parseFlexibleDateToIso(item.date, normalizeSubject, todayIso);
      if (startIso && dateIso && dateIso < startIso) continue;
      if (endIso && dateIso && dateIso > endIso) continue;
      if ((startIso || endIso) && !dateIso) continue;

      const textNorm = normalizeSubject(item.text).slice(0, 60);
      const dedupKey = `${dateIso || normalizeSubject(item.date)}|${normalizeSubject(item.subject)}|${textNorm}`;
      byKey.set(dedupKey, {
        dateDisplay: item.date || dateIso || "",
        dateIso,
        subject: item.subject || "",
        periodNumber: null,
        text: item.text || "",
        source: "dashboard"
      });
    }

    for (const ev of snapshot.scheduleEvents || []) {
      if (!ev.homeworkSnippet) continue;
      if (subjectFilter && !matchesText(ev.subject, subjectFilter)) continue;
      if (startIso && ev.dateIso < startIso) continue;
      if (endIso && ev.dateIso > endIso) continue;
      if (!startIso && !endIso && upcomingOnly && ev.dateIso < todayIso) continue;

      const textNorm = normalizeSubject(ev.homeworkSnippet).slice(0, 60);
      const dedupKey = `${ev.dateIso}|${normalizeSubject(ev.subject)}|${textNorm}`;
      const existing = byKey.get(dedupKey);
      if (existing) {
        existing.source = "both";
        existing.periodNumber = existing.periodNumber ?? ev.periodNumber;
        if (!existing.dateIso) existing.dateIso = ev.dateIso;
        if (!existing.dateDisplay) existing.dateDisplay = ev.dateDisplay;
        if (ev.homeworkSnippet.length > existing.text.length) {
          existing.text = ev.homeworkSnippet;
        }
      } else {
        byKey.set(dedupKey, {
          dateDisplay: ev.dateDisplay,
          dateIso: ev.dateIso,
          subject: ev.subject,
          periodNumber: ev.periodNumber,
          text: ev.homeworkSnippet,
          source: "schedule"
        });
      }
    }

    return Array.from(byKey.values()).sort((a, b) => {
      if (a.dateIso && b.dateIso) {
        const cmp = a.dateIso.localeCompare(b.dateIso);
        if (cmp !== 0) return cmp;
      } else if (a.dateIso) {
        return -1;
      } else if (b.dateIso) {
        return 1;
      }
      return (a.periodNumber || 0) - (b.periodNumber || 0);
    });
  }

  function buildOverviewPayload(snapshot, cached, fetchedAt, todayIso) {
    const activeSemester = inferActiveSemester(snapshot);
    const sem1Gpa = calculateOverallAverage(snapshot.sem1Grades);
    const sem2Gpa = calculateOverallAverage(snapshot.sem2Grades);
    const events = snapshot.scheduleEvents || [];

    const todayLessons = events.filter((e) => e.dateIso === todayIso).map(sanitizeLesson);
    const nextDate = events
      .filter((e) => e.dateIso && e.dateIso > todayIso)
      .map((e) => e.dateIso)
      .sort()[0] || null;
    const nextDayLessons = nextDate
      ? events.filter((e) => e.dateIso === nextDate).map(sanitizeLesson)
      : [];

    const mergedHw = buildMergedHomework(snapshot, todayIso, { upcomingOnly: true });
    const activeStudent = (snapshot.studentOptions || []).find((o) => o.isSelected) || null;

    return {
      generatedAt: new Date(nowFn()).toISOString(),
      fetchedAtIso: new Date(fetchedAt).toISOString(),
      cached,
      timezone: TIMEZONE,
      todayIso,
      todayWeekday: getWeekdayNameRo(todayIso),
      profile: {
        fullName: snapshot.profile?.fullName || "",
        className: snapshot.profile?.className || "",
        homeroomTeacher: snapshot.profile?.homeroomTeacher || "",
        schoolName: snapshot.profile?.schoolName || ""
      },
      activeStudent: activeStudent
        ? { id: activeStudent.id, name: activeStudent.name }
        : null,
      availableStudentsCount: (snapshot.studentOptions || []).length,
      activeSemester,
      gpa: {
        sem1: sem1Gpa,
        sem2: sem2Gpa,
        active: activeSemester === 2 ? sem2Gpa : sem1Gpa
      },
      attendance: {
        presencePercent: snapshot.presencePercent ?? 0,
        sem1: {
          motivated: snapshot.cumulativeAbsences?.sem1Motivated ?? 0,
          unmotivated: snapshot.cumulativeAbsences?.sem1Unmotivated ?? 0,
          total: snapshot.cumulativeAbsences?.sem1Total ?? 0
        },
        sem2: {
          motivated: snapshot.cumulativeAbsences?.sem2Motivated ?? 0,
          unmotivated: snapshot.cumulativeAbsences?.sem2Unmotivated ?? 0,
          total: snapshot.cumulativeAbsences?.sem2Total ?? 0
        }
      },
      replacements: {
        hasReplacements: Boolean(snapshot.hasReplacements),
        text: snapshot.replacementsText || ""
      },
      today: {
        dateIso: todayIso,
        weekday: getWeekdayNameRo(todayIso),
        lessons: todayLessons
      },
      nextSchoolDay: nextDate
        ? {
            dateIso: nextDate,
            weekday: getWeekdayNameRo(nextDate),
            lessons: nextDayLessons
          }
        : null,
      homework: {
        dashboardCount: (snapshot.homeworkItems || []).length,
        upcomingTotalCount: mergedHw.length,
        items: mergedHw.slice(0, 15)
      },
      recentEvaluations: snapshot.recentEvaluations || [],
      latestMessages: (snapshot.messages || []).slice(0, 5),
      hint: "Call get_lesson_detail(date, subject, periodNumber) for full lesson topic/homework/meeting links, or get_grades/get_schedule/get_absences/search_agenda for full data."
    };
  }

  function buildGradesPayload(snapshot, opts = {}) {
    const semFilter = String(opts.semester || "all");
    const subjectFilter = opts.subject || "";
    const includeDates = opts.includeDates !== false;
    const out = {
      activeSemester: inferActiveSemester(snapshot),
      formula: "Moldova: mean truncated to 2 decimals; with teza: (mean + teza) / 2 truncated to 2 decimals. Descriptor-only subjects are excluded from overall GPA."
    };

    if (semFilter === "all" || semFilter === "1") {
      const list = snapshot.sem1Grades || [];
      out.sem1 = {
        overallAverage: calculateOverallAverage(list),
        subjects: list
          .filter((s) => matchesText(s.subject, subjectFilter))
          .map((s) => formatSubjectGrade(s, list, includeDates))
      };
    }
    if (semFilter === "all" || semFilter === "2") {
      const list = snapshot.sem2Grades || [];
      out.sem2 = {
        overallAverage: calculateOverallAverage(list),
        subjects: list
          .filter((s) => matchesText(s.subject, subjectFilter))
          .map((s) => formatSubjectGrade(s, list, includeDates))
      };
    }
    return out;
  }

  function buildAbsencesPayload(snapshot, todayIso, opts = {}) {
    const filter = ["motivated", "unmotivated", "all"].includes(opts.filter) ? opts.filter : "all";
    const semester = ["1", "2", "all"].includes(String(opts.semester || "all"))
      ? String(opts.semester || "all")
      : "all";
    const sort = ["newest", "oldest", "most_per_day"].includes(opts.sort) ? opts.sort : "newest";
    const subjectFilter = opts.subject || "";
    const startIso = opts.startDate ? parseFlexibleDateToIso(opts.startDate, normalizeSubject, todayIso) : null;
    const endIso = opts.endDate ? parseFlexibleDateToIso(opts.endDate, normalizeSubject, todayIso) : null;
    if (opts.startDate && !startIso) throw new Error(`Invalid startDate: ${opts.startDate}`);
    if (opts.endDate && !endIso) throw new Error(`Invalid endDate: ${opts.endDate}`);
    const limit = parsePositiveInt(opts.limit, 100, 1, 300);

    const cum = snapshot.cumulativeAbsences || {};
    const cumulative = {
      presencePercent: snapshot.presencePercent ?? 0
    };
    if (semester === "all" || semester === "1") {
      cumulative.sem1 = {
        motivated: cum.sem1Motivated ?? 0,
        unmotivated: cum.sem1Unmotivated ?? 0,
        total: cum.sem1Total ?? 0
      };
    }
    if (semester === "all" || semester === "2") {
      cumulative.sem2 = {
        motivated: cum.sem2Motivated ?? 0,
        unmotivated: cum.sem2Unmotivated ?? 0,
        total: cum.sem2Total ?? 0
      };
    }

    const bySubject = (snapshot.subjectAbsences || [])
      .filter((s) => matchesText(s.subject, subjectFilter))
      .map((s) => {
        if (semester === "1") {
          return {
            subject: s.subject,
            motivated: s.sem1Motivated,
            unmotivated: s.sem1Unmotivated,
            total: s.sem1Total
          };
        }
        if (semester === "2") {
          return {
            subject: s.subject,
            motivated: s.sem2Motivated,
            unmotivated: s.sem2Unmotivated,
            total: s.sem2Total
          };
        }
        return s;
      });

    let daily = (snapshot.dailyAbsences || []).filter((a) => {
      if (filter === "motivated" && !a.isMotivated) return false;
      if (filter === "unmotivated" && a.isMotivated) return false;
      if (subjectFilter && !matchesText(a.subject, subjectFilter)) return false;
      const iso = parseFlexibleDateToIso(a.date, normalizeSubject, todayIso);
      if (startIso && iso && iso < startIso) return false;
      if (endIso && iso && iso > endIso) return false;
      return true;
    }).map((a) => ({
      date: a.date,
      dateIso: parseFlexibleDateToIso(a.date, normalizeSubject, todayIso),
      dateEpochDay: a.dateEpochDay || parseDisplayDateToEpochDay(a.date),
      periodNumber: a.periodNumber,
      subject: a.subject,
      status: a.isMotivated ? "motivated" : "unmotivated",
      isMotivated: Boolean(a.isMotivated),
      monthTitle: a.monthTitle || ""
    }));

    if (opts.groupByDay) {
      const groupedMap = new Map();
      for (const item of daily) {
        if (!groupedMap.has(item.date)) {
          groupedMap.set(item.date, {
            date: item.date,
            dateIso: item.dateIso,
            dateEpochDay: item.dateEpochDay,
            motivatedCount: 0,
            unmotivatedCount: 0,
            totalCount: 0,
            items: []
          });
        }
        const g = groupedMap.get(item.date);
        g.totalCount++;
        if (item.isMotivated) g.motivatedCount++;
        else g.unmotivatedCount++;
        g.items.push({
          periodNumber: item.periodNumber,
          subject: item.subject,
          status: item.status
        });
      }
      const groups = Array.from(groupedMap.values());
      if (sort === "oldest") {
        groups.sort((a, b) => a.dateEpochDay - b.dateEpochDay);
      } else if (sort === "most_per_day") {
        groups.sort((a, b) => b.totalCount - a.totalCount || b.dateEpochDay - a.dateEpochDay);
      } else {
        groups.sort((a, b) => b.dateEpochDay - a.dateEpochDay);
      }
      return {
        cumulative,
        bySubject,
        totalDailyGroups: groups.length,
        groups: groups.slice(0, limit).map(({ dateEpochDay, ...rest }) => rest)
      };
    }

    if (sort === "oldest") {
      daily.sort((a, b) => a.dateEpochDay - b.dateEpochDay || Number(a.periodNumber || 0) - Number(b.periodNumber || 0));
    } else if (sort === "most_per_day") {
      const dayCounts = new Map();
      for (const a of daily) dayCounts.set(a.date, (dayCounts.get(a.date) || 0) + 1);
      daily.sort(
        (a, b) =>
          (dayCounts.get(b.date) || 0) - (dayCounts.get(a.date) || 0) ||
          b.dateEpochDay - a.dateEpochDay ||
          Number(a.periodNumber || 0) - Number(b.periodNumber || 0)
      );
    } else {
      daily.sort((a, b) => b.dateEpochDay - a.dateEpochDay || Number(a.periodNumber || 0) - Number(b.periodNumber || 0));
    }

    return {
      cumulative,
      bySubject,
      totalDailyMatches: daily.length,
      daily: daily.slice(0, limit).map(({ dateEpochDay, ...rest }) => rest)
    };
  }

  function buildProfilePayload(snapshot) {
    return {
      profile: snapshot.profile || {},
      teachers: snapshot.teachers || [],
      replacements: {
        hasReplacements: Boolean(snapshot.hasReplacements),
        text: snapshot.replacementsText || ""
      },
      studentOptions: sanitizeStudentOptions(snapshot.studentOptions)
    };
  }

  function solveTargetGrade(existingGrades, teza, targetAverage) {
    const current = calculateSubjectAverage(existingGrades, teza);
    if (current != null && current >= targetAverage) {
      return { targetAverage, alreadyReached: true, minSingleGrade: null, minTensNeeded: 0 };
    }
    if (targetAverage > 10) {
      return { targetAverage, alreadyReached: false, possible: false, reason: "Maximum possible grade in Moldova is 10." };
    }

    for (let g = 1; g <= 10; g++) {
      const avg = calculateSubjectAverage([...existingGrades, g], teza);
      if (avg != null && avg >= targetAverage) {
        return {
          targetAverage,
          alreadyReached: false,
          possible: true,
          minSingleGrade: g,
          resultingAverage: avg
        };
      }
    }

    for (let count = 2; count <= 20; count++) {
      const extra = Array(count).fill(10);
      const avg = calculateSubjectAverage([...existingGrades, ...extra], teza);
      if (avg != null && avg >= targetAverage) {
        return {
          targetAverage,
          alreadyReached: false,
          possible: true,
          minSingleGrade: null,
          minTensNeeded: count,
          resultingAverageWithTens: avg
        };
      }
    }

    return {
      targetAverage,
      alreadyReached: false,
      possible: false,
      reason: "Cannot reach target within 20 grades of 10."
    };
  }

  async function executeTool(name, args = {}, auth) {
    const todayIso = todayIsoFn();

    switch (name) {
      case "get_overview": {
        const { snapshot, cached, fetchedAt } = await getSnapshot(auth, args);
        return buildOverviewPayload(snapshot, cached, fetchedAt, todayIso);
      }

      case "get_schedule": {
        const { snapshot, cached } = await getSnapshot(auth, args);
        const events = snapshot.scheduleEvents || [];
        let startIso = null;
        let endIso = null;

        if (args.date) {
          const single = parseFlexibleDateToIso(args.date, normalizeSubject, todayIso);
          if (!single) throw new Error(`Invalid date: ${args.date}`);
          startIso = single;
          endIso = single;
        } else if (args.startDate || args.endDate) {
          startIso = args.startDate ? parseFlexibleDateToIso(args.startDate, normalizeSubject, todayIso) : null;
          endIso = args.endDate ? parseFlexibleDateToIso(args.endDate, normalizeSubject, todayIso) : null;
          if (args.startDate && !startIso) throw new Error(`Invalid startDate: ${args.startDate}`);
          if (args.endDate && !endIso) throw new Error(`Invalid endDate: ${args.endDate}`);
        } else {
          const offset = Number.isInteger(args.weekOffset) ? args.weekOffset : 0;
          const monday = addDaysToIso(getMondayOfIsoWeek(todayIso), offset * 7);
          startIso = monday;
          endIso = addDaysToIso(monday, 6);
        }

        const limit = parsePositiveInt(args.limit, 100, 1, 300);
        const filtered = events.filter((ev) => {
          if (startIso && ev.dateIso < startIso) return false;
          if (endIso && ev.dateIso > endIso) return false;
          if (args.subject && !matchesText(ev.subject, args.subject)) return false;
          if (args.onlyWithHomework && !ev.homeworkSnippet) return false;
          if (args.onlyWithGrades && !ev.badgeText && ev.numericGrade == null && !ev.isAbsent) return false;
          return true;
        });

        return {
          cached,
          timezone: TIMEZONE,
          range: { startDate: startIso, endDate: endIso },
          totalMatches: filtered.length,
          lessons: filtered.slice(0, limit).map(sanitizeLesson)
        };
      }

      case "get_lesson_detail": {
        const dateIso = parseFlexibleDateToIso(args.date, normalizeSubject, todayIso);
        if (!dateIso) throw new Error(`Invalid date: ${args.date}`);
        const subjectQuery = String(args.subject || "").trim();
        if (!subjectQuery) throw new Error("Missing required argument: subject.");

        const { snapshot, sessionToken } = await getSnapshot(auth, args);
        const events = snapshot.scheduleEvents || [];
        let match = findMatchingLesson(events, {
          dateIso,
          periodNumber: args.periodNumber,
          subject: subjectQuery
        });
        if (!match) {
          // Fallback to substring match (e.g. "Mate" -> "Matematică")
          const dayMatches = events.filter((e) => e.dateIso === dateIso && matchesText(e.subject, subjectQuery));
          if (args.periodNumber != null) {
            match = dayMatches.find((e) => e.periodNumber === Number(args.periodNumber)) || dayMatches[0] || null;
          } else {
            match = dayMatches[0] || null;
          }
        }
        if (!match) {
          throw new Error(`No lesson matching "${subjectQuery}" found on ${dateIso}.`);
        }

        const targetStudentId = String(args.studentId || auth.studentId || "").trim();
        const detailKey = sha256Hex([
          buildAuthKey(auth, targetStudentId),
          match.dateIso,
          String(match.periodNumber),
          match.subject
        ]);
        const cachedDetail = detailCache.get(detailKey);
        if (!args.forceRefresh && cachedDetail && detailTtlMs > 0 && nowFn() - cachedDetail.fetchedAt < detailTtlMs) {
          return {
            cached: true,
            lesson: sanitizeLesson(match),
            detail: cachedDetail.detail
          };
        }

        const params = {
          detailUrl: match.detailUrl,
          dateIso: match.dateIso,
          periodNumber: match.periodNumber,
          subject: match.subject,
          username: auth.username,
          password: auth.password,
          userType: Number(auth.userType) === 1 ? 1 : 2,
          selectedStudentId: targetStudentId || undefined,
          sessionToken
        };

        const res = await coalesceInflight(
          buildRequestCoalesceKey("lessonDetail", params),
          () => handleLessonDetail(params)
        );
        setBoundedCache(detailCache, detailKey, { detail: res.detail, fetchedAt: nowFn() });

        // Keep sessionToken fresh in snapshot cache
        const snapKey = buildAuthKey(auth, targetStudentId);
        const existingSnap = snapshotCache.get(snapKey);
        if (existingSnap && res.sessionToken) {
          existingSnap.sessionToken = res.sessionToken;
        }

        return {
          cached: false,
          lesson: sanitizeLesson(match),
          detail: res.detail
        };
      }

      case "get_grades": {
        const { snapshot, cached } = await getSnapshot(auth, args);
        return { cached, ...buildGradesPayload(snapshot, args) };
      }

      case "simulate_grades": {
        const subjectQuery = String(args.subject || "").trim();
        if (!subjectQuery) throw new Error("Missing required argument: subject.");

        const { snapshot } = await getSnapshot(auth, args);
        const semester = args.semester === "1" || args.semester === "2"
          ? Number(args.semester)
          : inferActiveSemester(snapshot);
        const semSubjects = semester === 2 ? snapshot.sem2Grades || [] : snapshot.sem1Grades || [];
        const normQuery = normalizeSubject(subjectQuery);
        const match =
          semSubjects.find((s) => normalizeSubject(s.subject) === normQuery) ||
          semSubjects.find((s) => normalizeSubject(s.subject).includes(normQuery));

        if (!match) {
          throw new Error(`No subject matching "${subjectQuery}" found in semester ${semester}.`);
        }

        const evalType = getEvaluationType(match, semSubjects);
        if (evalType === "descriptor_only") {
          return {
            subject: match.subject,
            semester,
            evaluationType: evalType,
            note: "Descriptor-only subject: excluded from numeric averages and GPA."
          };
        }
        if (evalType === "qualifier") {
          return {
            subject: match.subject,
            semester,
            evaluationType: evalType,
            qualifiers: match.qualifiers || [],
            qualifierSummary: calculateQualifierSummary(match.qualifiers, match.officialAverage),
            note: "Qualifier-based subject: numeric average simulation does not apply."
          };
        }

        const addGrades = Array.isArray(args.addGrades)
          ? args.addGrades.map((g) => Math.trunc(Number(g))).filter((g) => Number.isFinite(g) && g >= 1 && g <= 10)
          : [];
        const effectiveTeza = args.simulatedTeza != null
          ? Math.trunc(Number(args.simulatedTeza))
          : match.teza ?? null;
        if (effectiveTeza != null && (effectiveTeza < 1 || effectiveTeza > 10)) {
          throw new Error("simulatedTeza must be an integer between 1 and 10.");
        }

        const currentGrades = match.numericGrades || [];
        const combinedGrades = [...currentGrades, ...addGrades];
        const currentAverage = calculateSubjectAverage(currentGrades, match.teza ?? null);
        const simulatedAverage = calculateSubjectAverage(combinedGrades, effectiveTeza);

        const currentOverall = calculateOverallAverage(semSubjects);
        const simulatedSubjects = semSubjects.map((s) =>
          s.subject === match.subject
            ? { ...s, numericGrades: combinedGrades, teza: effectiveTeza }
            : s
        );
        const simulatedOverall = calculateOverallAverage(simulatedSubjects);

        const result = {
          subject: match.subject,
          semester,
          current: {
            grades: currentGrades,
            teza: match.teza ?? null,
            liveAverage: currentAverage,
            officialAverage: match.officialAverage || null,
            overallSemesterGpa: currentOverall
          },
          simulated: {
            addedGrades: addGrades,
            grades: combinedGrades,
            teza: effectiveTeza,
            liveAverage: simulatedAverage,
            delta: currentAverage != null && simulatedAverage != null
              ? Number((simulatedAverage - currentAverage).toFixed(2))
              : null,
            overallSemesterGpa: simulatedOverall
          }
        };

        if (args.targetAverage != null) {
          const target = Number(args.targetAverage);
          if (!Number.isFinite(target) || target < 1 || target > 10) {
            throw new Error("targetAverage must be a number between 1 and 10.");
          }
          result.goal = solveTargetGrade(combinedGrades, effectiveTeza, target);
        }
        return result;
      }

      case "get_homework": {
        const { snapshot, cached } = await getSnapshot(auth, args);
        const limit = parsePositiveInt(args.limit, 50, 1, 200);
        const items = buildMergedHomework(snapshot, todayIso, args);
        return {
          cached,
          timezone: TIMEZONE,
          todayIso,
          totalMatches: items.length,
          items: items.slice(0, limit)
        };
      }

      case "get_absences": {
        const { snapshot, cached } = await getSnapshot(auth, args);
        return { cached, ...buildAbsencesPayload(snapshot, todayIso, args) };
      }

      case "get_messages": {
        const { snapshot, cached } = await getSnapshot(auth, args);
        const limit = parsePositiveInt(args.limit, 30, 1, 200);
        const filtered = (snapshot.messages || []).filter((m) => {
          if (args.subject && !matchesText(m.subject, args.subject)) return false;
          if (args.professor && !matchesText(m.professor, args.professor)) return false;
          if (args.query) {
            const blob = `${m.subject} ${m.professor} ${m.text} ${m.date}`;
            if (!matchesText(blob, args.query)) return false;
          }
          return true;
        });
        return {
          cached,
          totalMatches: filtered.length,
          messages: filtered.slice(0, limit)
        };
      }

      case "get_profile_and_teachers": {
        const { snapshot, cached } = await getSnapshot(auth, args);
        return { cached, ...buildProfilePayload(snapshot) };
      }

      case "search_agenda": {
        const query = String(args.query || "").trim();
        if (!query) throw new Error("Missing required argument: query.");
        const limit = parsePositiveInt(args.limitPerCategory, 10, 1, 50);
        const { snapshot, cached } = await getSnapshot(auth, args);

        const lessons = (snapshot.scheduleEvents || [])
          .filter((e) => matchesText(`${e.subject} ${e.teacher} ${e.homeworkSnippet || ""} ${e.room || ""} ${e.dateDisplay} ${e.badgeText || ""}`, query))
          .slice(0, limit)
          .map(sanitizeLesson);

        const homework = buildMergedHomework(snapshot, todayIso, { upcomingOnly: false })
          .filter((h) => matchesText(`${h.subject} ${h.text} ${h.dateDisplay}`, query))
          .slice(0, limit);

        const grades = [
          ...(snapshot.sem1Grades || []),
          ...(snapshot.sem2Grades || [])
        ]
          .filter((g) => matchesText(`${g.subject} ${(g.rawEntries || []).join(" ")} ${g.tezaRaw || ""}`, query))
          .slice(0, limit)
          .map((g) =>
            formatSubjectGrade(
              g,
              g.semester === 2 ? snapshot.sem2Grades || [] : snapshot.sem1Grades || [],
              false
            )
          );

        const messages = (snapshot.messages || [])
          .filter((m) => matchesText(`${m.subject} ${m.professor} ${m.text} ${m.date}`, query))
          .slice(0, limit);

        const absences = (snapshot.dailyAbsences || [])
          .filter((a) => matchesText(`${a.subject} ${a.date} ${a.isMotivated ? "motivat" : "nemotivat"}`, query))
          .slice(0, limit)
          .map((a) => ({
            date: a.date,
            periodNumber: a.periodNumber,
            subject: a.subject,
            status: a.isMotivated ? "motivated" : "unmotivated"
          }));

        const teachers = (snapshot.teachers || [])
          .filter((t) => matchesText(`${t.subject} ${t.teacherName}`, query))
          .slice(0, limit);

        return {
          cached,
          query,
          counts: {
            lessons: lessons.length,
            homework: homework.length,
            grades: grades.length,
            messages: messages.length,
            absences: absences.length,
            teachers: teachers.length
          },
          results: { lessons, homework, grades, messages, absences, teachers }
        };
      }

      case "list_students": {
        const { snapshot, cached } = await getSnapshot(auth, { forceRefresh: args.forceRefresh });
        return {
          cached,
          currentProfileName: snapshot.profile?.fullName || "",
          students: sanitizeStudentOptions(snapshot.studentOptions)
        };
      }

      default: {
        const err = new Error(`Unknown tool: ${name}`);
        err.rpcCode = -32602;
        throw err;
      }
    }
  }

  async function readResource(uri, auth) {
    const todayIso = todayIsoFn();
    const { snapshot, cached, fetchedAt } = await getSnapshot(auth);
    let data;
    switch (uri) {
      case "agenda://overview":
        data = buildOverviewPayload(snapshot, cached, fetchedAt, todayIso);
        break;
      case "agenda://profile":
        data = buildProfilePayload(snapshot);
        break;
      case "agenda://grades":
        data = buildGradesPayload(snapshot, { semester: "all", includeDates: true });
        break;
      case "agenda://homework":
        data = {
          todayIso,
          timezone: TIMEZONE,
          items: buildMergedHomework(snapshot, todayIso, { upcomingOnly: true })
        };
        break;
      case "agenda://absences":
        data = buildAbsencesPayload(snapshot, todayIso, { filter: "all", semester: "all", sort: "newest" });
        break;
      case "agenda://messages":
        data = { messages: snapshot.messages || [] };
        break;
      default: {
        const err = new Error(`Resource not found: ${uri}`);
        err.rpcCode = -32002;
        throw err;
      }
    }
    return {
      contents: [
        {
          uri,
          mimeType: "application/json",
          text: JSON.stringify(data, null, 2)
        }
      ]
    };
  }

  function negotiateProtocolVersion(requested) {
    if (typeof requested === "string" && SUPPORTED_PROTOCOL_VERSIONS.includes(requested)) {
      return requested;
    }
    return DEFAULT_PROTOCOL_VERSION;
  }

  async function handleJsonRpcMessage(msg, auth) {
    if (!msg || typeof msg !== "object" || Array.isArray(msg)) {
      return {
        jsonrpc: "2.0",
        id: null,
        error: { code: -32600, message: "Invalid Request" }
      };
    }

    const hasId = Object.prototype.hasOwnProperty.call(msg, "id") && msg.id !== undefined;
    const id = hasId ? msg.id : null;
    const method = msg.method;

    if (msg.jsonrpc !== "2.0" || typeof method !== "string") {
      return {
        jsonrpc: "2.0",
        id,
        error: { code: -32600, message: "Invalid Request: expected JSON-RPC 2.0 message with method." }
      };
    }

    // Notifications (no id) require no response
    if (!hasId) {
      return null;
    }

    const params = msg.params && typeof msg.params === "object" ? msg.params : {};

    try {
      switch (method) {
        case "initialize": {
          const protocolVersion = negotiateProtocolVersion(params.protocolVersion);
          return {
            jsonrpc: "2.0",
            id,
            result: {
              protocolVersion,
              capabilities: {
                tools: { listChanged: false },
                resources: { subscribe: false, listChanged: false }
              },
              serverInfo: SERVER_INFO,
              instructions: SERVER_INSTRUCTIONS
            }
          };
        }

        case "ping":
          return { jsonrpc: "2.0", id, result: {} };

        case "tools/list":
          return { jsonrpc: "2.0", id, result: { tools: TOOL_DEFINITIONS } };

        case "tools/call": {
          const toolName = params.name;
          if (typeof toolName !== "string" || !toolName) {
            return {
              jsonrpc: "2.0",
              id,
              error: { code: -32602, message: "Invalid params: missing tool name." }
            };
          }
          const toolArgs = params.arguments && typeof params.arguments === "object" ? params.arguments : {};
          try {
            const result = await executeTool(toolName, toolArgs, auth);
            return {
              jsonrpc: "2.0",
              id,
              result: {
                content: [{ type: "text", text: JSON.stringify(result, null, 2) }],
                isError: false
              }
            };
          } catch (toolErr) {
            if (toolErr?.rpcCode === -32602) {
              return {
                jsonrpc: "2.0",
                id,
                error: { code: -32602, message: redactErrorMessage(toolErr, [auth?.password]) }
              };
            }
            return {
              jsonrpc: "2.0",
              id,
              result: {
                content: [{ type: "text", text: `Error: ${redactErrorMessage(toolErr, [auth?.password])}` }],
                isError: true
              }
            };
          }
        }

        case "resources/list":
          return { jsonrpc: "2.0", id, result: { resources: RESOURCE_DEFINITIONS } };

        case "resources/templates/list":
          return { jsonrpc: "2.0", id, result: { resourceTemplates: [] } };

        case "resources/read": {
          const uri = params.uri;
          if (typeof uri !== "string" || !uri) {
            return {
              jsonrpc: "2.0",
              id,
              error: { code: -32602, message: "Invalid params: missing resource uri." }
            };
          }
          try {
            const result = await readResource(uri, auth);
            return { jsonrpc: "2.0", id, result };
          } catch (resErr) {
            const code = resErr?.rpcCode || -32603;
            return {
              jsonrpc: "2.0",
              id,
              error: { code, message: redactErrorMessage(resErr, [auth?.password]) }
            };
          }
        }

        default:
          return {
            jsonrpc: "2.0",
            id,
            error: { code: -32601, message: `Method not found: ${method}` }
          };
      }
    } catch (err) {
      return {
        jsonrpc: "2.0",
        id,
        error: { code: -32603, message: redactErrorMessage(err, [auth?.password]) }
      };
    }
  }

  async function handleJsonRpcPayload(payload, auth) {
    if (Array.isArray(payload)) {
      if (payload.length === 0) {
        return {
          jsonrpc: "2.0",
          id: null,
          error: { code: -32600, message: "Invalid Request: empty batch." }
        };
      }
      const responses = [];
      for (const msg of payload) {
        const res = await handleJsonRpcMessage(msg, auth);
        if (res !== null) responses.push(res);
      }
      return responses.length > 0 ? responses : null;
    }
    return handleJsonRpcMessage(payload, auth);
  }

  return {
    handleJsonRpcPayload,
    handleJsonRpcMessage,
    negotiateProtocolVersion,
    clearCaches() {
      snapshotCache.clear();
      detailCache.clear();
    },
    TOOL_DEFINITIONS,
    RESOURCE_DEFINITIONS,
    SERVER_INFO
  };
}

module.exports = {
  createMcpDispatcher,
  TOOL_DEFINITIONS,
  RESOURCE_DEFINITIONS,
  SERVER_INFO,
  SUPPORTED_PROTOCOL_VERSIONS,
  DEFAULT_PROTOCOL_VERSION,
  TIMEZONE,
  getTodayIsoInTz,
  addDaysToIso,
  getMondayOfIsoWeek
};
