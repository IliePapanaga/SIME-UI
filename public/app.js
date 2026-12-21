(function () {
  "use strict";

  const STORAGE_CREDS = "agenda_creds_v1";
  const STORAGE_SNAPSHOT = "agenda_snapshot_v1";
  const STORAGE_TOKEN = "agenda_token_v1";
  const STORAGE_THEME = "agenda_theme_v2";
  const STORAGE_HW_DONE = "agenda_hw_done_v1";
  const STORAGE_SCHED_LAYOUT = "agenda_sched_layout_v1";
  const STORAGE_DETAILS = "agenda_details_v1";
  const AUTO_SYNC_COOLDOWN_MS = 5 * 60 * 1000;

  const QUALIFIER_KEYWORDS = [
    "educatie fizica",
    "educatie muzicala",
    "educatie plastica",
    "educatie tehnologica"
  ];
  const DESCRIPTOR_ONLY_KEYWORDS = [
    "dezvoltare personala",
    "educatie pentru societate"
  ];
  const ROMAN_GRADE_VALUES = {
    i: 1, ii: 2, iii: 3, iv: 4, v: 5, vi: 6,
    vii: 7, viii: 8, ix: 9, x: 10, xi: 11, xii: 12
  };
  const SCHOOL_GRADE_RE = /^(?:(?:clasa|cl\.?)\s+)?(?:a\s+)?(1[0-2]|[1-9]|xii|xi|x|ix|viii|vii|vi|iv|v|iii|ii|i)(?:\s*[-–]\s*a(?=$|[\s\-–/.]))?(?:\s*[-–/.\s]?\s*[\p{L}][\p{L}0-9]{0,5})?$/u;
  const COLLEGE_SCHOOL_RE = /(?:^|[^a-zа-яё])(?:colegiu[a-z]*|centru(?:l)?\s+de\s+excelenta|колледж)/;
  const LOWER_SCHOOL_RE = /(?:^|[^a-zа-яё])(?:gimnaziu[a-z]*|scoala\s+primara|гимнази|начальная\s+школа)/;
  const COLLEGE_CLASS_RE = /(?:^|[^a-zа-яё])(?:colegiu[a-z]*|grupa|gr\.?|anul|an\.)(?=\s|\d|$)|^(?:[a-zа-яё]{1,5}\s*(?:[-–]\s*\d{2,4}|\d{3,4})[a-zа-яё]?|\d{3,4}[a-zа-яё]?)$/;
  const RO_MONTHS = {
    ianuarie: 1, februarie: 2, martie: 3, aprilie: 4, mai: 5, iunie: 6,
    iulie: 7, august: 8, septembrie: 9, octombrie: 10, noiembrie: 11, decembrie: 12
  };
  const RO_DAYS_FULL = ["Duminică", "Luni", "Marți", "Miercuri", "Joi", "Vineri", "Sâmbătă"];
  const RO_DAYS_SHORT = ["DUM", "LUN", "MAR", "MIE", "JOI", "VIN", "SÂM"];

  let deferredInstallPrompt = null;
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
    render();
  });

  if ("serviceWorker" in navigator) {
    const hadSwController = Boolean(navigator.serviceWorker.controller);
    if (hadSwController && typeof navigator.serviceWorker.addEventListener === "function") {
      let refreshingSw = false;
      navigator.serviceWorker.addEventListener("controllerchange", () => {
        if (!refreshingSw) {
          refreshingSw = true;
          window.location.reload();
        }
      });
    }
    navigator.serviceWorker.register("/sw.js").then((reg) => {
      if (reg && typeof reg.update === "function") reg.update().catch(() => {});
    }).catch(() => {});
  }

  function loadJson(key, fallback) {
    try {
      const raw = localStorage.getItem(key);
      return raw ? JSON.parse(raw) : fallback;
    } catch {
      return fallback;
    }
  }

  function saveJson(key, val) {
    try {
      if (val == null) localStorage.removeItem(key);
      else localStorage.setItem(key, JSON.stringify(val));
    } catch {}
  }

  function todayIsoLocal() {
    const d = new Date();
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  }

  function normalizeThemeMode(mode) {
    const norm = String(mode ?? "").trim().toLowerCase();
    if (norm === "amoled" || norm === "dark") return "dark";
    if (norm === "light") return "light";
    return "system";
  }

  function safeGetStorage(key) {
    try {
      return localStorage.getItem(key);
    } catch {
      return null;
    }
  }

  const state = {
    theme: normalizeThemeMode(safeGetStorage(STORAGE_THEME)),
    creds: loadJson(STORAGE_CREDS, null),
    sessionToken: loadJson(STORAGE_TOKEN, null),
    snapshot: loadJson(STORAGE_SNAPSHOT, null),
    hwDone: new Set(loadJson(STORAGE_HW_DONE, [])),
    tab: "home",
    selectedDateIso: todayIsoLocal(),
    highlightedSubject: null,
    selectedSemester: 1,
    isSimulatorMode: false,
    simMarks: {},
    simQualifiers: {},
    simTezas: {},
    absViewBySubject: false,
    absFilter: "all", // all | unmotivated | motivated
    absSort: "newest", // newest | oldest | most
    expandedSubjects: new Set(),
    showDossier: false,
    teacherQuery: "",
    lessonDetail: null, // { lesson, loading, detail, error }
    isSyncing: false,
    syncError: null,
    loginLoading: false,
    loginError: null,
    loginUserType: 2,
    loginUsername: "",
    loginPassword: "",
    loginShowPassword: false,
    pendingScrollCenter: false,
    scheduleLayout: localStorage.getItem(STORAGE_SCHED_LAYOUT) || "grid",
    lessonDetailsCache: loadJson(STORAGE_DETAILS, {})
  };
  if (state.creds?.username) state.loginUsername = state.creds.username;

  let eventsByDate = new Map();
  let eventsById = new Map();
  let syncEpoch = 0;

  function rebuildSnapshotIndex(snap) {
    eventsByDate = new Map();
    eventsById = new Map();
    const list = snap?.scheduleEvents || [];
    for (let i = 0; i < list.length; i++) {
      const ev = list[i];
      if (ev.id) eventsById.set(ev.id, ev);
      if (!eventsByDate.has(ev.dateIso)) eventsByDate.set(ev.dateIso, []);
      eventsByDate.get(ev.dateIso).push(ev);
    }
  }

  function getLessonsForDate(dateIso) {
    return eventsByDate.get(dateIso) || [];
  }

  if (state.snapshot) rebuildSnapshotIndex(state.snapshot);

  function resolveThemeMode(mode) {
    const normalized = normalizeThemeMode(mode);
    if (normalized === "system") {
      const prefersLight = window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches;
      return prefersLight ? "light" : "dark";
    }
    return normalized;
  }

  function applyTheme(mode) {
    state.theme = normalizeThemeMode(mode);
    try { localStorage.setItem(STORAGE_THEME, state.theme); } catch {}
    const resolved = resolveThemeMode(state.theme);
    document.documentElement.setAttribute("data-theme", resolved);
    const meta = document.getElementById("metaThemeColor");
    if (meta) {
      meta.setAttribute("content", resolved === "light" ? "#f4f4f5" : "#000000");
    }
  }
  applyTheme(state.theme);

  if (window.matchMedia) {
    const colorSchemeQuery = window.matchMedia("(prefers-color-scheme: light)");
    const onSystemThemeChange = () => {
      if (state.theme === "system") applyTheme("system");
    };
    if (colorSchemeQuery.addEventListener) {
      colorSchemeQuery.addEventListener("change", onSystemThemeChange);
    } else if (colorSchemeQuery.addListener) {
      colorSchemeQuery.addListener(onSystemThemeChange);
    }
  }

  function esc(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function normalizeSubject(s) {
    return String(s || "")
      .trim()
      .replace(/ş/g, "ș")
      .replace(/Ş/g, "Ș")
      .replace(/ţ/g, "ț")
      .replace(/Ţ/g, "Ț")
      .toLowerCase()
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .replace(/\s+/g, " ")
      .trim();
  }

  function parseDisplayDateToIso(disp) {
    const m = String(disp || "").trim().match(/^(\d{2})\.(\d{2})\.(\d{4})$/);
    return m ? `${m[3]}-${m[2]}-${m[1]}` : null;
  }

  function parseRomanianDateToIso(txt) {
    const iso = parseDisplayDateToIso(txt);
    if (iso) return iso;
    const parts = String(txt || "").trim().toLowerCase().split(/\s+/);
    if (parts.length < 3) return null;
    const day = parseInt(parts[0], 10);
    const month = RO_MONTHS[parts[1]];
    const year = parseInt(parts[2], 10);
    if (!day || !month || !year) return null;
    return `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
  }

  function formatIsoShort(iso) {
    const m = String(iso || "").match(/^(\d{4})-(\d{2})-(\d{2})$/);
    return m ? `${m[3]}.${m[2]}` : iso;
  }

  function formatDisplayShort(disp) {
    const parts = String(disp || "").trim().split(".");
    return parts.length >= 2 ? `${parts[0]}.${parts[1]}` : disp;
  }

  function addDaysIso(iso, deltaDays) {
    const d = new Date(`${iso}T12:00:00`);
    d.setDate(d.getDate() + deltaDays);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  }

  function getMondayIso(iso) {
    const d = new Date(`${iso}T12:00:00`);
    const day = d.getDay(); // 0=Sun..6=Sat
    const diff = day === 0 ? -6 : 1 - day;
    d.setDate(d.getDate() + diff);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  }

  function canonicalQualifier(raw) {
    const norm = normalizeSubject(raw);
    if (norm === "fb" || norm.includes("foarte bine")) return "Foarte bine";
    if (norm === "b" || norm === "bine") return "Bine";
    if (norm === "s" || norm === "suficient") return "Suficient";
    if (norm === "i" || norm.includes("insuficient") || norm.includes("nesuficient")) return "Insuficient";
    return null;
  }

  function isDescriptorOnlySubject(subjectName) {
    const norm = normalizeSubject(subjectName);
    return DESCRIPTOR_ONLY_KEYWORDS.some((k) => norm.includes(k));
  }

  function parseSchoolGradeLevel(className) {
    const norm = normalizeSubject(className || "");
    if (!norm) return null;
    const match = norm.match(SCHOOL_GRADE_RE);
    if (!match) return null;
    const token = match[1];
    return /^\d+$/.test(token) ? parseInt(token, 10) : (ROMAN_GRADE_VALUES[token] ?? null);
  }

  function canSimulateTeza(snapshot = state.snapshot) {
    if (!snapshot) return false;
    const allSubjects = [...(snapshot.sem1Grades || []), ...(snapshot.sem2Grades || [])];
    const hasRealTeza = allSubjects.some((sub) => {
      if (!sub || isDescriptorOnlySubject(sub.subject)) return false;
      if (sub.teza != null) return true;
      return Boolean(String(sub.tezaRaw ?? "").replace(/\u00a0/g, " ").trim());
    });
    if (hasRealTeza) return true;

    const schoolNorm = normalizeSubject(snapshot.profile?.schoolName || "");
    if (schoolNorm && COLLEGE_SCHOOL_RE.test(schoolNorm)) return true;

    const gradeLevel = parseSchoolGradeLevel(snapshot.profile?.className);
    if (gradeLevel != null) return gradeLevel >= 10;

    if (schoolNorm && LOWER_SCHOOL_RE.test(schoolNorm)) return false;

    const classNorm = normalizeSubject(snapshot.profile?.className || "");
    if (classNorm && COLLEGE_CLASS_RE.test(classNorm)) return true;

    return false;
  }

  function getEvaluationType(subject, allSemesterSubjects) {
    if (isDescriptorOnlySubject(subject.subject)) {
      return "DESCRIPTOR_ONLY";
    }
    if ((subject.numericGrades && subject.numericGrades.length > 0) || subject.teza != null) {
      return "NUMERIC";
    }
    if (subject.qualifiers && subject.qualifiers.length > 0) {
      return "QUALIFIER";
    }
    const norm = normalizeSubject(subject.subject);
    if (QUALIFIER_KEYWORDS.some((k) => norm.includes(k))) return "QUALIFIER";
    if (
      allSemesterSubjects &&
      allSemesterSubjects.some((s) => s.qualifiers && s.qualifiers.length > 0) &&
      allSemesterSubjects.every((s) => !s.numericGrades || s.numericGrades.length === 0)
    ) {
      return "QUALIFIER";
    }
    return "NUMERIC";
  }

  function truncateTo2(num) {
    if (num == null || Number.isNaN(Number(num))) return null;
    const n = Number(num);
    return Math.trunc(n * 100 + (n >= 0 ? 1e-9 : -1e-9)) / 100;
  }

  function formatAvg(num) {
    const t = truncateTo2(num);
    return t != null ? t.toFixed(2) : "—";
  }

  function calculateSubjectAvg(numericGrades, teza) {
    if ((!numericGrades || numericGrades.length === 0) && teza == null) return null;
    if (!numericGrades || numericGrades.length === 0) return truncateTo2(Number(teza));
    const mean = numericGrades.reduce((a, b) => a + b, 0) / numericGrades.length;
    const raw = teza != null ? (mean + Number(teza)) / 2 : mean;
    return truncateTo2(raw);
  }

  function calculateQualifierSummary(qualifiers, officialAvg) {
    const mapPts = { "Foarte bine": 4, Bine: 3, Suficient: 2, Insuficient: 1 };
    const pts = (qualifiers || []).map((q) => mapPts[canonicalQualifier(q)]).filter(Boolean);
    if (pts.length === 0) return officialAvg || null;
    const avg = Math.min(4, Math.max(1, Math.round(pts.reduce((a, b) => a + b, 0) / pts.length)));
    return ["Insuficient", "Suficient", "Bine", "Foarte bine"][avg - 1];
  }

  function getNumericTier(num) {
    if (num == null || Number.isNaN(num)) return "";
    if (num >= 9) return "high";
    if (num >= 7) return "mid";
    return "low";
  }

  function getMarkKeycapTier(dg) {
    if (dg.numericValue != null) {
      return `tier-${getNumericTier(Number(dg.numericValue))}`;
    }
    if (dg.rawText) return "tier-qual";
    return "";
  }

  function parseEvalTokens(raw) {
    return String(raw ?? "")
      .split("/")
      .map((s) => s.trim())
      .filter(Boolean);
  }

  function isAbsentToken(tok) {
    return String(tok ?? "").trim().toLowerCase() === "a";
  }

  function lessonHasAbsence(lesson) {
    return Boolean(lesson?.isAbsent) || parseEvalTokens(lesson?.badgeText).some(isAbsentToken);
  }

  function lessonHasMark(lesson) {
    if (lesson?.numericGrade != null) return true;
    return parseEvalTokens(lesson?.badgeText).some((t) => !isAbsentToken(t));
  }

  function renderEvalBadge(text, { isAbsent = false, numericGrade = null, isQualifier = false, isDescriptor = false, small = false } = {}) {
    const sm = small ? " sm" : "";
    if (isAbsent) {
      return `<span class="eval-badge abs${sm}">ABS</span>`;
    }
    if (isDescriptor) {
      return `<span class="eval-badge descriptor${sm}">${esc(text)}</span>`;
    }
    const rawStr = String(text ?? "").trim();
    if (isQualifier || canonicalQualifier(rawStr) != null) {
      return `<span class="eval-badge qualifier${sm}">${esc(rawStr)}</span>`;
    }
    const parsed = numericGrade != null ? Number(numericGrade) : (/^\d+([.,]\d+)?$/.test(rawStr) ? parseFloat(rawStr.replace(",", ".")) : null);
    if (parsed != null && !Number.isNaN(parsed)) {
      const tier = getNumericTier(parsed);
      return `<span class="eval-badge grade-${tier}${sm}">${esc(rawStr)}</span>`;
    }
    return `<span class="eval-badge descriptor${sm}">${esc(rawStr)}</span>`;
  }

  function renderEvalTokens(rawText, { isAbsent = false, numericGrade = null, isDescriptorSubject = false, small = false, prefix = "", wrap = true } = {}) {
    const tokens = parseEvalTokens(rawText);
    if (isAbsent && !tokens.some(isAbsentToken)) {
      tokens.unshift("a");
    }
    if (tokens.length === 0) {
      return "";
    }
    const badges = tokens.map((tok) => {
      if (isAbsentToken(tok)) {
        return renderEvalBadge("ABS", { isAbsent: true, small });
      }
      const isNum = !isDescriptorSubject && /^\d+([.,]\d+)?$/.test(tok);
      const numVal = isNum ? parseFloat(tok.replace(",", ".")) : (tokens.length === 1 && !isDescriptorSubject ? numericGrade : null);
      const isQual = !isDescriptorSubject && !isNum && canonicalQualifier(tok) != null;
      const isDesc = isDescriptorSubject || (!isNum && !isQual);
      const label = prefix ? `${prefix}${tok}` : tok;
      return renderEvalBadge(label, {
        numericGrade: numVal,
        isQualifier: isQual,
        isDescriptor: isDesc,
        small
      });
    });
    if (wrap && badges.length > 1) {
      return `<span class="eval-badge-group">${badges.join("")}</span>`;
    }
    return badges.join("");
  }

  function getEnrichedSemesterSubjects(sem) {
    const raw = (sem === 1 ? state.snapshot?.sem1Grades : state.snapshot?.sem2Grades) || [];
    const allowTezaSim = canSimulateTeza();
    return raw.map((sub) => {
      const simNums = state.simMarks[sub.subject] || [];
      const simQuals = state.simQualifiers[sub.subject] || [];
      const descriptorOnly = isDescriptorOnlySubject(sub.subject);
      const simTeza = allowTezaSim && !descriptorOnly && state.simTezas[sub.subject] != null
        ? Number(state.simTezas[sub.subject])
        : null;
      const effectiveTeza = simTeza != null ? simTeza : sub.teza;
      const extraNums = simNums.map((v, i) => ({
        id: `sim_${i}`, numericValue: v, rawText: String(v), dateDisplay: "Sim.", isSimulated: true
      }));
      const extraQuals = simQuals.map((q, i) => ({
        id: `simq_${i}`, numericValue: null, rawText: q, dateDisplay: "Sim.", isSimulated: true
      }));
      const combinedNums = [...(sub.numericGrades || []), ...simNums];
      const combinedQuals = [...(sub.qualifiers || []), ...simQuals];
      return {
        ...sub,
        datedGrades: [...(sub.datedGrades || []), ...extraNums, ...extraQuals],
        numericGrades: combinedNums,
        qualifiers: combinedQuals,
        simTeza,
        effectiveTeza,
        liveAverage: descriptorOnly ? null : calculateSubjectAvg(combinedNums, effectiveTeza)
      };
    });
  }

  function getLiveOverallAverage(sem = state.selectedSemester) {
    const subjects = getEnrichedSemesterSubjects(sem);
    const avgs = subjects.map((s) => s.liveAverage).filter((v) => v != null);
    if (avgs.length === 0) return null;
    return truncateTo2(avgs.reduce((a, b) => a + b, 0) / avgs.length);
  }

  function hasAnySimulated() {
    return Object.values(state.simMarks).some((l) => l.length > 0) ||
      Object.values(state.simQualifiers).some((l) => l.length > 0) ||
      (canSimulateTeza() && Object.values(state.simTezas).some((v) => v != null));
  }

  async function apiCall(payload) {
    const resp = await fetch("/api/sime", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    const data = await resp.json().catch(() => ({}));
    if (!resp.ok) {
      throw new Error(data.error || `Eroare server (${resp.status})`);
    }
    return data;
  }

  function clearLessonDetailsCache() {
    state.lessonDetailsCache = {};
    saveJson(STORAGE_DETAILS, null);
  }

  function lessonDetailCacheKey(lesson) {
    if (!lesson) return "";
    const studentScope = state.snapshot?.profile?.permanentCode || state.snapshot?.profile?.fullName || "";
    return `${studentScope}_${lesson.dateIso || ""}_${lesson.periodNumber || ""}_${normalizeSubject(lesson.subject || "")}`;
  }

  function applySyncedSnapshot(data, { resetSims = false, clearDetails = false } = {}) {
    if (clearDetails) clearLessonDetailsCache();
    if (data.snapshot && !data.snapshot.updatedAtMillis) {
      data.snapshot.updatedAtMillis = Date.now();
    }
    state.snapshot = data.snapshot;
    state.sessionToken = data.sessionToken;
    rebuildSnapshotIndex(data.snapshot);
    if (resetSims) {
      state.simMarks = {};
      state.simQualifiers = {};
      state.simTezas = {};
    }
    saveJson(STORAGE_SNAPSHOT, data.snapshot);
    saveJson(STORAGE_TOKEN, data.sessionToken);
  }

  function getActiveStudentId() {
    const selected = (state.snapshot?.studentOptions || []).find((o) => o.isSelected);
    return selected?.id || state.sessionToken?.selectedStudentId || "";
  }

  function formatStudentName(raw) {
    return String(raw || "")
      .trim()
      .toLowerCase()
      .split(/\s+/)
      .filter(Boolean)
      .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
      .join(" ");
  }

  function formatStudentChipLabel(opt, allOpts) {
    const formatted = formatStudentName(opt?.name || "");
    if (!allOpts || allOpts.length <= 1) return formatted;
    const wordsList = allOpts.map((o) => formatStudentName(o?.name || "").split(" ").filter(Boolean));
    const firstWord = wordsList[0]?.[0];
    const allShareSurname = firstWord && wordsList.every((w) => w.length >= 2 && w[0] === firstWord);
    if (allShareSurname) {
      return formatted.split(" ").slice(1).join(" ") || formatted;
    }
    return formatted;
  }

  function renderStudentSwitcherBar() {
    const opts = state.snapshot?.studentOptions || [];
    if (opts.length <= 1) return "";
    return `
      <div class="student-bar">
        <div class="student-bar-inner">
          ${opts.map((o) => `
            <button type="button" class="student-chip ${o.isSelected ? "active" : ""}" data-switch-student="${esc(o.switchUrl)}" data-student-id="${esc(o.id)}" ${state.isSyncing ? "disabled" : ""}>
              ${esc(formatStudentChipLabel(o, opts))}
            </button>
          `).join("")}
        </div>
      </div>
    `;
  }

  async function syncPortal({ silent = false } = {}) {
    if (!isLoggedIn()) return;
    if (state.isSyncing) return;
    const epoch = syncEpoch;
    state.isSyncing = true;
    state.syncError = null;
    render({ part: "chrome" });
    try {
      const data = await apiCall({
        action: "sync",
        username: state.creds?.username,
        password: state.creds?.password,
        userType: state.creds?.userType || 2,
        sessionToken: state.sessionToken,
        selectedStudentId: getActiveStudentId()
      });
      if (epoch !== syncEpoch) return;
      applySyncedSnapshot(data, { clearDetails: !silent });
    } catch (err) {
      if (epoch !== syncEpoch) return;
      if (!silent || !state.snapshot) {
        state.syncError = err.message || "Sincronizarea a eșuat.";
      }
    } finally {
      if (epoch === syncEpoch) {
        state.isSyncing = false;
        if (isLoggedIn()) {
          if (state.showDossier || state.lessonDetail) {
            render({ part: "chrome" });
            render({ part: "tab" });
          } else {
            render({ part: "all" });
          }
        }
      }
    }
  }

  async function handleLoginSubmit(username, password, userType, stayLoggedIn) {
    const domUser = document.getElementById("inpUser")?.value;
    const domPass = document.getElementById("inpPass")?.value;
    const finalUser = String(username || domUser || "").trim();
    const finalPass = String(password || domPass || "");
    if (!finalUser || !finalPass) {
      state.loginError = "Introdu numele de utilizator și parola.";
      render({ part: "all" });
      return;
    }
    syncEpoch++;
    const epoch = syncEpoch;
    state.loginLoading = true;
    state.loginError = null;
    render({ part: "all" });
    try {
      const data = await apiCall({
        action: "sync",
        username: finalUser,
        password: finalPass,
        userType
      });
      if (epoch !== syncEpoch) return;
      if (stayLoggedIn) {
        state.creds = { username: finalUser, password: finalPass, userType, stayLoggedIn: true };
        saveJson(STORAGE_CREDS, state.creds);
      } else {
        state.creds = null;
        saveJson(STORAGE_CREDS, null);
      }
      applySyncedSnapshot(data, { resetSims: true, clearDetails: true });
      state.loginPassword = "";
      state.tab = "home";
    } catch (err) {
      if (epoch !== syncEpoch) return;
      state.loginError = err.message || "Autentificare eșuată.";
    } finally {
      if (epoch === syncEpoch) {
        state.loginLoading = false;
        render({ part: "all" });
      }
    }
  }

  async function openLessonDetail(lesson) {
    if (!lesson.detailUrl) return;
    const cacheKey = lessonDetailCacheKey(lesson);
    const cachedDetail = cacheKey && state.lessonDetailsCache ? state.lessonDetailsCache[cacheKey] : null;
    if (cachedDetail) {
      state.lessonDetail = { lesson, loading: false, detail: cachedDetail, error: null };
      render({ part: "modals" });
      return;
    }
    const epoch = syncEpoch;
    state.lessonDetail = { lesson, loading: true, detail: null, error: null };
    render({ part: "modals" });
    try {
      const data = await apiCall({
        action: "lessonDetail",
        detailUrl: lesson.detailUrl,
        dateIso: lesson.dateIso,
        periodNumber: lesson.periodNumber,
        subject: lesson.subject,
        username: state.creds?.username,
        password: state.creds?.password,
        userType: state.creds?.userType || 2,
        sessionToken: state.sessionToken,
        selectedStudentId: getActiveStudentId()
      });
      if (epoch !== syncEpoch) return;
      if (data.sessionToken) {
        state.sessionToken = data.sessionToken;
        saveJson(STORAGE_TOKEN, data.sessionToken);
      }
      if (cacheKey && data.detail) {
        state.lessonDetailsCache = { ...(state.lessonDetailsCache || {}), [cacheKey]: data.detail };
        saveJson(STORAGE_DETAILS, state.lessonDetailsCache);
      }
      state.lessonDetail = { lesson, loading: false, detail: data.detail, error: null };
    } catch (err) {
      if (epoch !== syncEpoch) return;
      state.lessonDetail = { lesson, loading: false, detail: null, error: err.message };
    }
    render({ part: "modals" });
  }

  async function switchStudent(switchUrl, studentId = "") {
    const targetId = studentId || "";
    const activeId = getActiveStudentId();
    if (targetId && activeId && targetId === activeId) {
      if (state.showDossier) {
        state.showDossier = false;
        render({ part: "modals" });
      }
      return;
    }
    syncEpoch++;
    const epoch = syncEpoch;
    state.showDossier = false;
    state.lessonDetail = null;
    state.highlightedSubject = null;
    state.syncError = null;
    state.isSyncing = true;
    render({ part: "all" });
    try {
      const data = await apiCall({
        action: "switchStudent",
        switchUrl,
        studentId: targetId,
        username: state.creds?.username,
        password: state.creds?.password,
        userType: state.creds?.userType || 2,
        sessionToken: state.sessionToken
      });
      if (epoch !== syncEpoch) return;
      state.expandedSubjects = new Set();
      applySyncedSnapshot(data, { resetSims: true, clearDetails: true });
    } catch (err) {
      if (epoch !== syncEpoch) return;
      state.syncError = err.message;
    } finally {
      if (epoch === syncEpoch) {
        state.isSyncing = false;
        render({ part: "all" });
      }
    }
  }

  function jumpToScheduleDate(dateIso, subjectToHighlight = null, openDetail = false) {
    state.selectedDateIso = dateIso;
    state.highlightedSubject = subjectToHighlight;
    state.tab = "schedule";
    state.pendingScrollCenter = true;
    render({ part: "tab" });
    if (openDetail && subjectToHighlight) {
      const norm = normalizeSubject(subjectToHighlight);
      const candidates = getLessonsForDate(dateIso).filter(
        (e) => normalizeSubject(e.subject) === norm
      );
      const best = candidates.find((e) => e.numericGrade != null) || candidates[0];
      if (best) openLessonDetail(best);
    }
  }

  function isLoggedIn() {
    return Boolean(state.snapshot && (state.creds || state.sessionToken));
  }

  // Icons SVG helper (dual outline + fill variants for SF-Symbols-style tabs)
  const ICONS = {
    brand: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20"/><path d="M8 7h8M8 11h6"/></svg>`,
    home: `<svg class="icon-outline" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 10.2 12 3l9 7.2V20a1.5 1.5 0 0 1-1.5 1.5h-5V15a1 1 0 0 0-1-1h-3a1 1 0 0 0-1 1v6.5h-5A1.5 1.5 0 0 1 3 20z"/></svg>`,
    homeFill: `<svg class="icon-fill" viewBox="0 0 24 24" fill="currentColor"><path d="M11.4 2.4a1 1 0 0 1 1.2 0l9 7.2a1 1 0 0 1 .4.8V20a2 2 0 0 1-2 2h-4.5a1 1 0 0 1-1-1v-5.5a.5.5 0 0 0-.5-.5h-4a.5.5 0 0 0-.5.5V21a1 1 0 0 1-1 1H4a2 2 0 0 1-2-2v-9.6a1 1 0 0 1 .4-.8z"/></svg>`,
    schedule: `<svg class="icon-outline" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4.5" width="18" height="16.5" rx="3"/><path d="M16 2.5v4M8 2.5v4M3 9.5h18"/></svg>`,
    scheduleFill: `<svg class="icon-fill" viewBox="0 0 24 24" fill="currentColor"><path d="M7.5 2a1 1 0 0 1 1 1v1h7V3a1 1 0 1 1 2 0v1h1A3.5 3.5 0 0 1 22 7.5V9H2V7.5A3.5 3.5 0 0 1 5.5 4h1V3a1 1 0 0 1 1-1ZM2 10.5h20v8A3.5 3.5 0 0 1 18.5 22h-13A3.5 3.5 0 0 1 2 18.5zm5 3a1 1 0 1 0 0 2h2a1 1 0 1 0 0-2zm8 0a1 1 0 1 0 0 2h2a1 1 0 1 0 0-2z"/></svg>`,
    grades: `<svg class="icon-outline" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M22 9.5 12 4.5 2 9.5l10 5 10-5z"/><path d="M6 12v4.8c0 1.4 2.7 3.2 6 3.2s6-1.8 6-3.2V12"/></svg>`,
    gradesFill: `<svg class="icon-fill" viewBox="0 0 24 24" fill="currentColor"><path d="M11.55 3.6a1 1 0 0 1 .9 0l9.5 4.75a1 1 0 0 1 0 1.8l-9.5 4.75a1 1 0 0 1-.9 0l-9.5-4.75a1 1 0 0 1 0-1.8z"/><path d="M5 13.15l6.1 3.05a2 2 0 0 0 1.8 0L19 13.15V17c0 1.85-3.13 4-7 4s-7-2.15-7-4z"/></svg>`,
    absences: `<svg class="icon-outline" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4.5" width="18" height="16.5" rx="3"/><path d="M16 2.5v4M8 2.5v4M3 9.5h18m-11.5 3.8 5 4.4m0-4.4-5 4.4"/></svg>`,
    absencesFill: `<svg class="icon-fill" viewBox="0 0 24 24" fill="currentColor"><path d="M7.5 2a1 1 0 0 1 1 1v1h7V3a1 1 0 1 1 2 0v1h1A3.5 3.5 0 0 1 22 7.5V9H2V7.5A3.5 3.5 0 0 1 5.5 4h1V3a1 1 0 0 1 1-1ZM2 10.5h20v8A3.5 3.5 0 0 1 18.5 22h-13A3.5 3.5 0 0 1 2 18.5zm7.8 2.7a1 1 0 0 0-1.4 1.4l2.1 2.1-2.1 2.1a1 1 0 1 0 1.4 1.4l2.1-2.1 2.1 2.1a1 1 0 0 0 1.4-1.4l-2.1-2.1 2.1-2.1a1 1 0 0 0-1.4-1.4l-2.1 2.1z"/></svg>`,
    messages: `<svg class="icon-outline" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2.5" y="4.5" width="19" height="15" rx="3"/><path d="m3.5 7 7.6 5.4a1.5 1.5 0 0 0 1.8 0L20.5 7"/></svg>`,
    messagesFill: `<svg class="icon-fill" viewBox="0 0 24 24" fill="currentColor"><path d="M5.5 4.5h13A3 3 0 0 1 21.5 7.5v.15l-8.63 5.75a1.6 1.6 0 0 1-1.74 0L2.5 7.65V7.5a3 3 0 0 1 3-3Zm-3 5.55V16.5a3 3 0 0 0 3 3h13a3 3 0 0 0 3-3v-6.45l-7.53 5.02a3.6 3.6 0 0 1-3.94 0z"/></svg>`,
    refresh: `<svg viewBox="0 0 24 24" width="17" height="17" stroke="currentColor" fill="none" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12a9 9 0 1 1-2.64-6.36"/><path d="M21 3v6h-6"/></svg>`,
    left: `<svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" fill="none" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m15 18-6-6 6-6"/></svg>`,
    right: `<svg viewBox="0 0 24 24" width="18" height="18" stroke="currentColor" fill="none" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m9 18 6-6-6-6"/></svg>`,
    chevron: `<svg class="row-chevron" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="m9 18 6-6-6-6"/></svg>`,
    close: `<svg viewBox="0 0 24 24" width="16" height="16" stroke="currentColor" fill="none" stroke-width="2.4" stroke-linecap="round"><path d="M18 6 6 18M6 6l12 12"/></svg>`,
    check: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>`,
    sort: `<svg viewBox="0 0 24 24" width="15" height="15" stroke="currentColor" fill="none" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><path d="m7 15 5 5 5-5M7 9l5-5 5 5"/></svg>`,
    external: `<svg viewBox="0 0 24 24" width="15" height="15" stroke="currentColor" fill="none" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M7 17 17 7M9 7h8v8"/></svg>`,
    book: `<svg viewBox="0 0 24 24" width="16" height="16" stroke="currentColor" fill="none" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20"/></svg>`,
    task: `<svg viewBox="0 0 24 24" width="16" height="16" stroke="currentColor" fill="none" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="4" width="16" height="17" rx="3"/><path d="M8.5 9h7M8.5 13h7M8.5 17h4"/></svg>`,
    note: `<svg viewBox="0 0 24 24" width="16" height="16" stroke="currentColor" fill="none" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15a2.5 2.5 0 0 1-2.5 2.5H8l-4 3.5V6.5A2.5 2.5 0 0 1 6.5 4h12A2.5 2.5 0 0 1 21 6.5z"/></svg>`
  };

  const SUBJECT_ACCENTS = [
    "var(--subj-0)",
    "var(--subj-1)",
    "var(--subj-2)",
    "var(--subj-3)",
    "var(--subj-4)"
  ];

  function getSubjectAccentColor(subject) {
    const s = normalizeSubject(subject);
    if (!s) return SUBJECT_ACCENTS[0];
    let hash = 0;
    for (let i = 0; i < s.length; i++) {
      hash = (hash * 31 + s.charCodeAt(i)) >>> 0;
    }
    return SUBJECT_ACCENTS[hash % SUBJECT_ACCENTS.length];
  }

  function renderAttendanceRing(percent, size = 46) {
    const p = Math.max(0, Math.min(100, Number(percent || 0)));
    const stroke = size >= 54 ? 6 : 4.5;
    const r = (size - stroke) / 2;
    const circ = 2 * Math.PI * r;
    const offset = circ * (1 - p / 100);
    const color = p >= 85 ? "var(--green)" : p >= 70 ? "var(--text-primary)" : p >= 55 ? "var(--orange)" : "var(--red)";
    return `
      <span class="ring-wrap" style="width:${size}px;height:${size}px;">
        <svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}">
          <circle class="ring-track" cx="${size / 2}" cy="${size / 2}" r="${r}" stroke-width="${stroke}" />
          <circle class="ring-progress" cx="${size / 2}" cy="${size / 2}" r="${r}" stroke-width="${stroke}" stroke="${color}" stroke-dasharray="${circ.toFixed(2)}" stroke-dashoffset="${offset.toFixed(2)}" />
        </svg>
      </span>
    `;
  }

  function formatRomanianTodaySubtitle() {
    const d = new Date();
    const dayName = RO_DAYS_FULL[d.getDay()];
    const monthNames = ["ianuarie", "februarie", "martie", "aprilie", "mai", "iunie", "iulie", "august", "septembrie", "octombrie", "noiembrie", "decembrie"];
    return `${dayName}, ${d.getDate()} ${monthNames[d.getMonth()]}`;
  }

  function formatDayHeaderTitle(dIso) {
    const d = new Date(`${dIso}T12:00:00`);
    const dayName = RO_DAYS_FULL[d.getDay()];
    return `${dayName}, ${formatIsoShort(dIso)}`;
  }

  function getTabSubtitle(p) {
    if (state.tab === "home") return formatRomanianTodaySubtitle();
    if (state.tab === "grades") return `Semestrul ${state.selectedSemester === 1 ? "I" : "II"}`;
    if (state.tab === "schedule") return p.className ? `Clasa ${p.className}` : "Săptămânal";
    if (state.tab === "absences") return p.className ? `Clasa ${p.className}` : "Situație semestrială";
    return p.shortName || p.fullName || "Profesori";
  }

  const TABS = [
    { id: "home", label: "Acasă", icon: `${ICONS.home}${ICONS.homeFill}` },
    { id: "schedule", label: "Orar", icon: `${ICONS.schedule}${ICONS.scheduleFill}` },
    { id: "grades", label: "Reușita", icon: `${ICONS.grades}${ICONS.gradesFill}` },
    { id: "absences", label: "Absențe", icon: `${ICONS.absences}${ICONS.absencesFill}` },
    { id: "messages", label: "Mesaje", icon: `${ICONS.messages}${ICONS.messagesFill}` }
  ];

  function renderLogin() {
    const saved = state.creds;
    const savedInitials = (saved?.username || "AE").slice(0, 2).toUpperCase();
    return `
      <div class="login-wrap">
        <div class="login-hero">
          <div class="brand-mark lg">${ICONS.brand}</div>
          <h1 class="login-title">Agenda</h1>
        </div>

        ${saved ? `
          <div id="savedCardBox" class="card highlighted card-pad" style="margin-bottom:14px;">
            <div class="saved-account-row">
              <span class="avatar-circle">${esc(savedInitials)}</span>
              <div style="min-width:0;">
                <div style="font-size:15.5px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(saved.username)}</div>
                <div class="label-caption">${saved.userType === 1 ? "Cont părinte" : "Cont elev"} · salvat local</div>
              </div>
            </div>
            <button id="btnOneTap" class="btn-primary" ${state.loginLoading ? "disabled" : ""}>
              ${state.loginLoading ? "Se conectează..." : "Continuă"}
            </button>
          </div>
        ` : ""}

        <form id="loginForm" class="card card-pad" style="display:flex;flex-direction:column;gap:14px;">
          ${saved ? `<div class="label-sub" style="font-weight:600;">Alt cont</div>` : ""}
          <div class="seg-trough">
            <button type="button" class="seg-btn ${state.loginUserType === 2 ? "active" : ""}" data-ut="2">Elev</button>
            <button type="button" class="seg-btn ${state.loginUserType === 1 ? "active" : ""}" data-ut="1">Părinte</button>
          </div>

          <div class="input-group">
            <label class="label-caption" for="inpUser" style="padding-left:2px;">Nume utilizator</label>
            <input id="inpUser" class="text-input" type="text" autocomplete="username" autocapitalize="none" autocorrect="off" spellcheck="false" placeholder="Introdu numele de utilizator" value="${esc(state.loginUsername)}" />
          </div>

          <div class="input-group">
            <label class="label-caption" for="inpPass" style="padding-left:2px;">Parolă</label>
            <div style="position:relative;">
              <input id="inpPass" class="text-input" type="${state.loginShowPassword ? "text" : "password"}" autocomplete="current-password" placeholder="Introdu parola" value="${esc(state.loginPassword)}" style="padding-right:74px;" />
              <button type="button" id="togglePass" style="position:absolute;right:12px;top:50%;transform:translateY(-50%);z-index:3;background:none;border:none;color:var(--text-secondary);font-size:13px;font-weight:600;cursor:pointer;padding:6px 4px;">
                ${state.loginShowPassword ? "Ascunde" : "Arată"}
              </button>
            </div>
          </div>

          <label style="display:flex;align-items:center;justify-content:space-between;gap:12px;cursor:pointer;padding:2px 2px;">
            <div>
              <div style="font-size:14px;font-weight:500;">Rămâi conectat</div>
              <div class="label-caption">Datele rămân salvate local în browser</div>
            </div>
            <span class="ios-switch">
              <input id="chkStay" type="checkbox" checked />
              <span class="ios-switch-track"></span>
            </span>
          </label>

          <div id="loginErrorSlot">${state.loginError ? `<div class="rose" style="font-size:13px;font-weight:500;">${esc(state.loginError)}</div>` : ""}</div>

          <button id="btnLoginSubmit" type="submit" class="${saved ? "btn-outline" : "btn-primary"}" ${state.loginLoading ? "disabled" : ""}>
            ${state.loginLoading ? "Se autentifică..." : saved ? "Conectează-te" : "Autentificare"}
          </button>
        </form>

        <p class="label-caption" style="margin-top:18px;text-align:center;line-height:1.5;">
          Datele vin direct din agenda.sime.md și rămân pe dispozitivul tău.
        </p>
      </div>
    `;
  }

  function renderHome() {
    const s = state.snapshot;
    const events = s.scheduleEvents || [];
    const today = todayIsoLocal();
    const todayLessons = getLessonsForDate(today);

    let previewDate = today;
    let previewTitle = "Astăzi";
    let previewLessons = todayLessons;

    if (previewLessons.length === 0) {
      const next = events.find((e) => e.dateIso > today);
      if (next) {
        previewDate = next.dateIso;
        const d = new Date(`${next.dateIso}T12:00:00`);
        previewTitle = `${RO_DAYS_FULL[d.getDay()]}, ${formatIsoShort(next.dateIso)}`;
        previewLessons = getLessonsForDate(next.dateIso);
      } else {
        const prev = [...events].reverse().find((e) => e.dateIso <= today);
        if (prev) {
          previewDate = prev.dateIso;
          previewTitle = `Ultima zi cu ore (${formatIsoShort(prev.dateIso)})`;
          previewLessons = getLessonsForDate(prev.dateIso);
        } else {
          previewTitle = "Orarul zilei";
        }
      }
    }

    const cum = s.cumulativeAbsences || {};
    const totalAbs = (cum.sem1Total || 0) + (cum.sem2Total || 0);
    const unmotAbs = (cum.sem1Unmotivated || 0) + (cum.sem2Unmotivated || 0);
    const motAbs = (cum.sem1Motivated || 0) + (cum.sem2Motivated || 0);
    const overall = getLiveOverallAverage(state.selectedSemester);
    const overallTxt = formatAvg(overall);
    const pres = s.presencePercent || 0;

    const lessonsHtml = previewLessons.length === 0
      ? `<div class="card card-pad"><span class="secondary" style="font-size:14px;">Nicio lecție programată.</span></div>`
      : `<div class="card">${previewLessons.map((l) => {
          const meta = [l.room ? `Cab. ${l.room}` : "", l.teacher].filter(Boolean).join(" · ");
          const accentColor = getSubjectAccentColor(l.subject);
          const isDescSub = isDescriptorOnlySubject(l.subject);
          const right = (l.badgeText || l.isAbsent)
            ? renderEvalTokens(l.badgeText, {
                isAbsent: l.isAbsent,
                numericGrade: isDescSub ? null : l.numericGrade,
                isDescriptorSubject: isDescSub,
                small: true
              })
            : ICONS.chevron;
          return `
            <div class="ledger-row inset-time" data-open-lesson="${esc(l.id)}">
              <span class="lesson-period-tag">${l.periodNumber}</span>
              <span class="secondary" style="width:42px;font-size:12.5px;font-weight:500;flex-shrink:0;">${esc(l.startTime)}</span>
              <span class="subject-accent-bar" style="background:${accentColor};"></span>
              <div style="flex:1;min-width:0;">
                <div style="font-size:15px;font-weight:600;letter-spacing:-0.2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(l.subject)}</div>
                ${meta ? `<div class="label-caption" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:1px;">${esc(meta)}</div>` : ""}
              </div>
              ${right}
            </div>
          `;
        }).join("")}</div>`;

    const hwItems = s.homeworkItems || [];
    const hwHtml = hwItems.length === 0
      ? `<div class="card card-pad"><span class="secondary" style="font-size:14px;">Nicio temă afișată momentan.</span></div>`
      : `<div class="card">${hwItems.map((hw) => {
          const done = state.hwDone.has(hw.id);
          return `
            <div class="ledger-row inset-check" style="align-items:flex-start;" data-toggle-hw="${esc(hw.id)}">
              <span class="hw-check ${done ? "done" : ""}">${done ? ICONS.check : ""}</span>
              <div style="flex:1;min-width:0;">
                <div style="display:flex;justify-content:space-between;align-items:baseline;gap:8px;">
                  <span class="${done ? "hw-done" : ""}" style="font-size:14.5px;font-weight:600;letter-spacing:-0.15px;">${esc(hw.subject)}</span>
                  <span class="label-caption" style="flex-shrink:0;">${esc(formatDisplayShort(hw.date))}</span>
                </div>
                <div class="${done ? "hw-done" : "secondary"}" style="font-size:13.5px;line-height:1.42;margin-top:2px;">${esc(hw.text)}</div>
              </div>
            </div>
          `;
        }).join("")}</div>`;

    const evals = s.recentEvaluations || [];
    const evalsHtml = evals.length === 0
      ? `<div class="card card-pad"><span class="secondary" style="font-size:14px;">Nu există note recente.</span></div>`
      : `<div class="card">${evals.map((ev) => {
          const dIso = parseDisplayDateToIso(ev.date);
          const isDescSub = isDescriptorOnlySubject(ev.subject);
          const rawGrade = String(ev.grade || "").trim();
          const badge = renderEvalTokens(rawGrade, {
            isDescriptorSubject: isDescSub
          });
          return `
            <div class="ledger-row" ${dIso ? `data-jump="${esc(dIso)}|${esc(ev.subject)}|1"` : ""}>
              <span class="label-caption" style="width:42px;flex-shrink:0;">${esc(formatDisplayShort(ev.date))}</span>
              <span style="flex:1;min-width:0;font-size:14.5px;font-weight:500;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(ev.subject)}</span>
              ${badge}
              ${dIso ? ICONS.chevron : ""}
            </div>
          `;
        }).join("")}</div>`;

    return `
      <div class="bento-metrics">
        <div class="metric-card" data-tab="grades">
          <div class="metric-label">Media</div>
          <div class="metric-body">
            <div style="min-width:0;">
              <div class="metric-value">${esc(overallTxt)}</div>
              <div class="metric-sub">Sem. ${state.selectedSemester === 1 ? "I" : "II"}</div>
            </div>
          </div>
        </div>
        <div class="metric-card" data-tab="absences">
          <div class="metric-label">Prezență</div>
          <div class="metric-body">
            <div style="min-width:0;">
              <div class="metric-value">${esc(pres)}%</div>
              <div class="metric-sub">Semestrial</div>
            </div>
            <span class="ring-mobile-hide">${renderAttendanceRing(pres, 42)}</span>
          </div>
        </div>
        <div class="metric-card" data-tab="absences">
          <div class="metric-label">Absențe</div>
          <div class="metric-body">
            <div style="min-width:0;">
              <div class="metric-value">${totalAbs}</div>
              <div class="metric-sub"><span class="metric-sub-long">${unmotAbs} nemot. · ${motAbs} mot.</span><span class="metric-sub-short">${unmotAbs} nemot.</span></div>
            </div>
          </div>
        </div>
      </div>

      ${s.hasReplacements && s.replacementsText ? `
        <div class="notice-card">
          <div class="notice-title">Lecții înlocuite</div>
          <div class="notice-body">${esc(s.replacementsText)}</div>
        </div>
      ` : ""}

      <div class="grid-two">
        <div>
          <div class="section-head">
            <span class="section-title">${esc(previewTitle)}</span>
            <button class="section-action" data-jump="${esc(previewDate)}||0">Orar ${ICONS.chevron}</button>
          </div>
          ${lessonsHtml}
        </div>

        <div style="display:flex;flex-direction:column;gap:20px;">
          <div>
            <div class="section-head">
              <span class="section-title">Teme</span>
            </div>
            ${hwHtml}
          </div>

          <div>
            <div class="section-head">
              <span class="section-title">Note recente</span>
              <button class="section-action" data-tab="grades">Toate ${ICONS.chevron}</button>
            </div>
            ${evalsHtml}
          </div>
        </div>
      </div>
    `;
  }

  function renderSchedule() {
    const todayIso = todayIsoLocal();
    const selIso = state.selectedDateIso || todayIso;
    const mondayIso = getMondayIso(selIso);
    const todayMondayIso = getMondayIso(todayIso);
    const satIso = addDaysIso(mondayIso, 5);
    const hasSaturday = getLessonsForDate(satIso).length > 0;
    const numDays = hasSaturday ? 6 : 5;
    const weekDays = Array.from({ length: numDays }, (_, i) => addDaysIso(mondayIso, i));
    const endRange = hasSaturday ? satIso : addDaysIso(mondayIso, 4);
    const weekRange = `${formatIsoShort(mondayIso)} – ${formatIsoShort(endRange)}`;
    const dayLessonsMap = weekDays.map((dIso) => getLessonsForDate(dIso));
    const weekHasAny = dayLessonsMap.some((list) => list.length > 0);
    const isListMode = state.scheduleLayout === "list";

    const boardClass = isListMode
      ? "week-board list-mode"
      : `week-board compact-cols cols-${numDays}`;

    const weekCardsHtml = !weekHasAny
      ? `<div class="card card-pad" style="padding:36px 20px;text-align:center;"><span class="secondary" style="font-size:15px;">Nu există lecții înregistrate pentru săptămâna ${esc(weekRange)}.</span></div>`
      : `<div class="${boardClass}">
          ${weekDays.map((dIso, idx) => {
            const isSel = dIso === selIso;
            const isToday = dIso === todayIso;
            const lessons = dayLessonsMap[idx];
            const countLabel = lessons.length === 1 ? "1 oră" : `${lessons.length} ore`;
            const normHi = state.highlightedSubject ? normalizeSubject(state.highlightedSubject) : null;
            const highlightCard = isToday || (isSel && Boolean(state.highlightedSubject));

            const rowsHtml = lessons.length === 0
              ? `<div class="label-caption" style="padding:8px 16px 16px;">Nicio lecție înregistrată</div>`
              : lessons.map((l) => {
                  const rowHi = isSel && normHi && normalizeSubject(l.subject) === normHi;
                  const meta = [l.teacher, l.room ? `Cab. ${l.room}` : ""].filter(Boolean).join(" · ");
                  const accentColor = getSubjectAccentColor(l.subject);
                  const isDescSub = isDescriptorOnlySubject(l.subject);
                  const rightHtml = (l.badgeText || l.isAbsent)
                    ? renderEvalTokens(l.badgeText, {
                        isAbsent: l.isAbsent,
                        numericGrade: isDescSub ? null : l.numericGrade,
                        isDescriptorSubject: isDescSub,
                        small: true
                      })
                    : "";
                  return `
                    <div class="ledger-row inset-time ${rowHi ? "lesson-highlight" : ""}" style="align-items:flex-start;" data-open-lesson="${esc(l.id)}">
                      <div class="lesson-time-col">
                        <span class="lesson-time-start">${esc(l.startTime)}</span>
                        <span class="lesson-time-end">${esc(l.endTime)}</span>
                      </div>
                      <span class="subject-accent-bar" style="background:${accentColor};margin-top:2px;"></span>
                      <div style="flex:1;min-width:0;">
                        <div style="font-size:14px;font-weight:600;line-height:1.25;letter-spacing:-0.15px;">${esc(l.subject)}</div>
                        ${meta ? `<div class="label-caption" style="margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(meta)}</div>` : ""}
                        ${l.homeworkSnippet ? `<div class="secondary" style="font-size:12px;line-height:1.35;margin-top:4px;overflow-wrap:anywhere;">Temă: ${esc(l.homeworkSnippet)}</div>` : ""}
                      </div>
                      ${rightHtml}
                    </div>
                  `;
                }).join("");

            return `
              <div class="card ${highlightCard ? "highlighted" : ""}" id="day-card-${esc(dIso)}">
                <div class="week-day-head">
                  <div style="display:flex;align-items:center;gap:8px;min-width:0;">
                    <span class="week-day-title">${esc(formatDayHeaderTitle(dIso))}</span>
                    ${isToday ? `<span class="badge-azi">Azi</span>` : ""}
                  </div>
                  <span class="label-caption" style="flex-shrink:0;">${countLabel}</span>
                </div>
                <div class="hairline-inset"></div>
                ${rowsHtml}
              </div>
            `;
          }).join("")}
        </div>`;

    return `
      <div class="week-header">
        <button class="glass-icon-btn" data-select-date="${esc(addDaysIso(selIso, -7))}" title="Săptămâna anterioară">${ICONS.left}</button>
        <div class="week-center">
          <span class="week-range-label">${esc(weekRange)}</span>
          ${mondayIso !== todayMondayIso ? `<button class="glass-pill-btn" data-select-date="${esc(todayIso)}" style="padding:5px 12px;font-size:12.5px;">Azi</button>` : ""}
          <div class="schedule-layout-toggle" role="group" aria-label="Mod afișare orar">
            <button class="schedule-layout-btn ${!isListMode ? "active" : ""}" data-sched-layout="grid">Grilă</button>
            <button class="schedule-layout-btn ${isListMode ? "active" : ""}" data-sched-layout="list">Listă</button>
          </div>
        </div>
        <button class="glass-icon-btn" data-select-date="${esc(addDaysIso(selIso, 7))}" title="Săptămâna următoare">${ICONS.right}</button>
      </div>
      ${weekCardsHtml}
    `;
  }

  function renderGrades() {
    const allowTezaSim = canSimulateTeza();
    const subjects = getEnrichedSemesterSubjects(state.selectedSemester);
    const overall = getLiveOverallAverage(state.selectedSemester);
    const anySim = hasAnySimulated();
    const getTezaDisplay = (sub) =>
      String(sub.tezaRaw ?? (sub.teza != null ? sub.teza : "")).replace(/\u00a0/g, " ").trim();
    const totalMarks = subjects.reduce(
      (a, b) => a + (isDescriptorOnlySubject(b.subject) ? 0 : ((b.numericGrades?.length || 0) + (b.effectiveTeza != null ? 1 : 0))),
      0
    );
    const tezaCount = subjects.filter(
      (s) => !isDescriptorOnlySubject(s.subject) && (s.effectiveTeza != null || Boolean(getTezaDisplay(s)))
    ).length;
    const tezaSummary = tezaCount > 0 ? ` · ${tezaCount === 1 ? "1 teză" : `${tezaCount} teze`}` : "";
    const gradedCount = subjects.filter((s) => s.liveAverage != null).length;

    const cardsHtml = subjects.length === 0
      ? `<div class="card card-pad"><span class="secondary" style="font-size:14px;">Nu sunt evaluări pentru Semestrul ${state.selectedSemester}.</span></div>`
      : `<div class="grades-grid">${subjects.map((sub) => {
          const evalType = getEvaluationType(sub, subjects);
          const activeSimTeza = allowTezaSim && evalType === "NUMERIC" ? sub.simTeza : null;
          const hasSimSub = (state.simMarks[sub.subject]?.length > 0) ||
            (state.simQualifiers[sub.subject]?.length > 0) ||
            activeSimTeza != null;
          const qualSummary = evalType === "QUALIFIER" ? calculateQualifierSummary(sub.qualifiers, sub.officialAverage) : null;
          const tezaDisplay = getTezaDisplay(sub);

          let rightHeader = "";
          if (evalType === "QUALIFIER") {
            rightHeader = qualSummary
              ? renderEvalBadge(qualSummary, { isQualifier: true })
              : `<span class="muted" style="font-size:16px;font-weight:600;">—</span>`;
          } else if (evalType === "DESCRIPTOR_ONLY") {
            rightHeader = renderEvalBadge("Descriptori", { isDescriptor: true });
          } else if (sub.liveAverage != null) {
            rightHeader = renderEvalBadge(formatAvg(sub.liveAverage), { numericGrade: sub.liveAverage });
          } else {
            rightHeader = `<span class="muted" style="font-size:18px;font-weight:600;">—</span>`;
          }

          const meta = sub.officialAverage ? `Medie oficială: ${sub.officialAverage}` : "";

          const renderGradeKeycap = (dg) => {
            const clickable = dg.isSimulated || Boolean(dg.dateIso);
            const dLabel = dg.isSimulated ? "Sim." : (dg.dateDisplay ? formatDisplayShort(dg.dateDisplay) : "");
            const tierCls = evalType === "DESCRIPTOR_ONLY"
              ? "tier-desc"
              : (dg.isSimulated ? "simulated" : getMarkKeycapTier(dg));
            const attr = dg.isSimulated
              ? `data-pop-sim="${esc(sub.subject)}|${dg.numericValue == null ? "q" : "n"}"`
              : (dg.dateIso ? `data-jump="${esc(dg.dateIso)}|${esc(sub.subject)}|1"` : "");
            return `
              <div class="mark-keycap ${tierCls} ${clickable ? "clickable" : ""}" ${attr}>
                <span class="mark-val" style="${dg.rawText.length > 3 ? "font-size:13px;" : ""}">${esc(dg.rawText)}</span>
                ${dLabel ? `<span class="mark-date">${esc(dLabel)}</span>` : ""}
              </div>
            `;
          };

          const realGrades = (sub.datedGrades || []).filter((dg) => !dg.isSimulated);
          const simGrades = (sub.datedGrades || []).filter((dg) => dg.isSimulated);
          let tezaKeycapHtml = "";
          if (tezaDisplay) {
            const tezaNum = sub.teza != null
              ? Number(sub.teza)
              : (/^\d+([.,]\d+)?$/.test(tezaDisplay) ? parseFloat(tezaDisplay.replace(",", ".")) : null);
            const tezaTierCls = evalType === "DESCRIPTOR_ONLY"
              ? "tier-desc"
              : (tezaNum != null && !Number.isNaN(tezaNum) ? `tier-${getNumericTier(tezaNum)}` : "tier-qual");
            const overriddenCls = activeSimTeza != null ? " overridden" : "";
            const titleTxt = activeSimTeza != null
              ? "Notă teză reală (înlocuită temporar de simulare)"
              : "Notă teză semestrială (50% din medie)";
            tezaKeycapHtml = `
              <div class="mark-keycap teza-keycap ${tezaTierCls}${overriddenCls}" title="${titleTxt}">
                <span class="mark-val" style="${tezaDisplay.length > 3 ? "font-size:13px;" : ""}">${esc(tezaDisplay)}</span>
                <span class="teza-label">Teză</span>
              </div>
            `;
          }
          let simTezaKeycapHtml = "";
          if (activeSimTeza != null) {
            simTezaKeycapHtml = `
              <div class="mark-keycap teza-keycap simulated clickable" data-pop-sim="${esc(sub.subject)}|t" title="Apasă pentru a elimina teza simulată">
                <span class="mark-val">${esc(activeSimTeza)}</span>
                <span class="teza-label">Teză sim.</span>
              </div>
            `;
          }

          const hasGradesOrTeza = realGrades.length > 0 || simGrades.length > 0 || Boolean(tezaDisplay) || activeSimTeza != null;
          let bodyHtml = "";
          if (hasGradesOrTeza) {
            bodyHtml = `<div class="hairline" style="margin:12px 0;"></div><div class="chips-flow">${realGrades.map(renderGradeKeycap).join("")}${tezaKeycapHtml}${simTezaKeycapHtml}${simGrades.map(renderGradeKeycap).join("")}</div>`;
          } else if (evalType === "DESCRIPTOR_ONLY") {
            bodyHtml = `<div class="descriptor-banner">Evaluare prin descriptori</div>`;
          } else {
            const emptyTxt = evalType === "QUALIFIER"
              ? "Niciun calificativ înregistrat"
              : "Nicio notă înregistrată";
            bodyHtml = `<div class="label-caption" style="margin-top:10px;">${emptyTxt}</div>`;
          }

          let simBarHtml = "";
          if (state.isSimulatorMode && evalType !== "DESCRIPTOR_ONLY") {
            if (evalType === "QUALIFIER") {
              const buttons = ["Foarte bine", "Bine", "Suficient"].map((q) =>
                `<button class="sim-btn" data-add-sim-q="${esc(sub.subject)}|${esc(q)}">+${q}</button>`
              ).join("");
              simBarHtml = `
                <div class="sim-bar">
                  <div style="display:flex;gap:6px;flex-wrap:wrap;">${buttons}</div>
                  ${hasSimSub ? `<button class="text-action-btn" data-reset-sim="${esc(sub.subject)}">Șterge</button>` : ""}
                </div>
              `;
            } else if (!allowTezaSim) {
              const opts = [10, 9, 8, 7, 6, 5];
              const markBtns = opts.map((m) =>
                `<button class="sim-btn" data-add-sim-n="${esc(sub.subject)}|${m}">+${m}</button>`
              ).join("");
              simBarHtml = `
                <div class="sim-bar">
                  <div class="sim-grid">${markBtns}</div>
                  ${hasSimSub ? `<button class="text-action-btn" data-reset-sim="${esc(sub.subject)}">Șterge</button>` : ""}
                </div>
              `;
            } else {
              const opts = [10, 9, 8, 7, 6, 5];
              const markBtns = opts.map((m) =>
                `<button class="sim-btn" data-add-sim-n="${esc(sub.subject)}|${m}">+${m}</button>`
              ).join("");
              const tezaBtns = opts.map((m) =>
                `<button class="sim-btn ${activeSimTeza === m ? "active" : ""}" data-set-sim-t="${esc(sub.subject)}|${m}" aria-pressed="${activeSimTeza === m ? "true" : "false"}">${m}</button>`
              ).join("");
              const hintTxt = activeSimTeza != null && tezaDisplay
                ? `Teza reală (${esc(tezaDisplay)}) e înlocuită temporar`
                : (activeSimTeza != null
                  ? "Teza contează 50% din medie"
                  : "Apasă pe o notă simulată pentru a o șterge");
              simBarHtml = `
                <div class="sim-bar-panel">
                  <div class="sim-row">
                    <span class="sim-row-label">Notă</span>
                    <div class="sim-grid">${markBtns}</div>
                  </div>
                  <div class="hairline"></div>
                  <div class="sim-row">
                    <span class="sim-row-label ${activeSimTeza != null ? "is-active" : ""}">Teză<span class="sim-row-sub">50%</span></span>
                    <div class="sim-grid">${tezaBtns}</div>
                  </div>
                  ${hasSimSub ? `
                    <div class="hairline"></div>
                    <div class="sim-bar-foot">
                      <span class="label-caption" style="font-size:11px;">${hintTxt}</span>
                      <button class="text-action-btn" data-reset-sim="${esc(sub.subject)}">Șterge</button>
                    </div>
                  ` : ""}
                </div>
              `;
            }
          }

          return `
            <div class="card subject-card ${hasSimSub ? "sim-active" : ""}">
              <div class="subject-card-head">
                <div style="min-width:0;">
                  <div class="subject-name">${esc(sub.subject)}</div>
                  ${meta ? `<div class="subject-meta">${esc(meta)}</div>` : ""}
                </div>
                ${rightHeader}
              </div>
              ${bodyHtml}
              ${simBarHtml}
            </div>
          `;
        }).join("")}</div>`;

    return `
      <div class="seg-trough">
        <button class="seg-btn ${state.selectedSemester === 1 ? "active" : ""}" data-sem="1">Semestrul I</button>
        <button class="seg-btn ${state.selectedSemester === 2 ? "active" : ""}" data-sem="2">Semestrul II</button>
      </div>

      <div class="hero-summary card ${anySim ? "sim-active" : ""}">
        <div class="hero-top">
          <div style="min-width:0;">
            <div class="hero-label">${anySim ? "Media generală (simulare)" : "Media generală"}</div>
            <div class="hero-meta">${totalMarks} evaluări${tezaSummary} · ${gradedCount} discipline</div>
          </div>
          <div class="hero-number ${anySim ? "sim" : ""}">${formatAvg(overall)}</div>
        </div>
        <div class="hero-footer">
          <span class="label-caption">
            ${state.isSimulatorMode
              ? (allowTezaSim ? "Adaugă note sau o teză pentru a vedea impactul" : "Adaugă note pentru a vedea impactul asupra mediei")
              : "Apasă pe o notă datată pentru a deschide lecția"}
          </span>
          <div style="display:flex;align-items:center;gap:8px;">
            ${anySim ? `<button class="text-action-btn" data-reset-sim="">Resetează</button>` : ""}
            <button id="toggleSimBtn" class="glass-pill-btn ${state.isSimulatorMode ? "sim-on" : ""}">
              ${state.isSimulatorMode ? "Închide simulator" : "Simulare medie"}
            </button>
          </div>
        </div>
      </div>

      ${cardsHtml}
    `;
  }

  function renderAbsences() {
    const s = state.snapshot;
    const cum = s.cumulativeAbsences || {};
    const total = (cum.sem1Total || 0) + (cum.sem2Total || 0);
    const mot = (cum.sem1Motivated || 0) + (cum.sem2Motivated || 0);
    const unmot = (cum.sem1Unmotivated || 0) + (cum.sem2Unmotivated || 0);
    const pres = s.presencePercent || 0;

    const absFrac = Math.max(0, 100 - pres);
    const motW = total > 0 ? (absFrac * (mot / total)) : 0;
    const unmotW = total > 0 ? (absFrac * (unmot / total)) : 0;

    const sortLabels = { newest: "Noi", oldest: "Vechi", most: "Multe/zi" };

    let listHtml = "";
    if (!state.absViewBySubject) {
      const filtered = (s.dailyAbsences || []).filter((a) => {
        if (state.absFilter === "unmotivated") return !a.isMotivated;
        if (state.absFilter === "motivated") return a.isMotivated;
        return true;
      });
      const groupsMap = new Map();
      for (const a of filtered) {
        if (!groupsMap.has(a.date)) groupsMap.set(a.date, []);
        groupsMap.get(a.date).push(a);
      }
      const groups = [...groupsMap.entries()].map(([dateDisplay, items]) => {
        items.sort((x, y) => (parseInt(x.periodNumber, 10) || 99) - (parseInt(y.periodNumber, 10) || 99));
        return {
          dateDisplay,
          epoch: items[0]?.dateEpochDay || 0,
          items,
          motCount: items.filter((i) => i.isMotivated).length,
          unmotCount: items.filter((i) => !i.isMotivated).length
        };
      });
      if (state.absSort === "newest") groups.sort((a, b) => b.epoch - a.epoch);
      else if (state.absSort === "oldest") groups.sort((a, b) => a.epoch - b.epoch);
      else groups.sort((a, b) => b.items.length - a.items.length || b.epoch - a.epoch);

      listHtml = groups.length === 0
        ? `<div class="card card-pad"><span class="secondary" style="font-size:14px;">Nu există absențe pentru filtrul selectat.</span></div>`
        : `<div class="grid-two">${groups.map((g) => {
            const dIso = parseDisplayDateToIso(g.dateDisplay);
            const dayName = dIso ? RO_DAYS_FULL[new Date(`${dIso}T12:00:00`).getDay()] : "";
            const header = dayName ? `${dayName}, ${g.dateDisplay}` : g.dateDisplay;
            const summary = [
              g.unmotCount > 0 ? `${g.unmotCount} nemot.` : "",
              g.motCount > 0 ? `${g.motCount} mot.` : ""
            ].filter(Boolean).join(" · ");
            return `
              <div class="card card-pad">
                <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;${dIso ? "cursor:pointer;" : ""}" ${dIso ? `data-jump="${esc(dIso)}||0"` : ""}>
                  <span style="font-size:15px;font-weight:600;letter-spacing:-0.2px;">${esc(header)}</span>
                  ${summary ? `<span class="eval-badge sm ${g.unmotCount > 0 ? "abs" : ""}">${esc(summary)}</span>` : ""}
                </div>
                <div class="chips-flow" style="margin-top:12px;gap:7px;">
                  ${g.items.map((a) => `
                    <span class="abs-lesson-pill ${a.isMotivated ? "motivated" : "unmotivated"}" ${dIso ? `data-jump="${esc(dIso)}|${esc(a.subject)}|0"` : ""}>
                      <span class="dot" style="background:${a.isMotivated ? "var(--text-tertiary)" : "var(--badge-abs-text)"};"></span>
                      Ora ${esc(a.periodNumber)} · ${esc(a.subject)}
                    </span>
                  `).join("")}
                </div>
              </div>
            `;
          }).join("")}</div>`;
    } else {
      const subjs = (s.subjectAbsences || [])
        .map((it) => ({
          ...it,
          mot: (it.sem1Motivated || 0) + (it.sem2Motivated || 0),
          unmot: (it.sem1Unmotivated || 0) + (it.sem2Unmotivated || 0),
          tot: (it.sem1Total || 0) + (it.sem2Total || 0)
        }))
        .filter((it) => {
          if (state.absFilter === "unmotivated") return it.unmot > 0;
          if (state.absFilter === "motivated") return it.mot > 0;
          return it.tot > 0;
        })
        .sort((a, b) => {
          if (state.absFilter === "unmotivated") return b.unmot - a.unmot;
          if (state.absFilter === "motivated") return b.mot - a.mot;
          return b.tot - a.tot;
        });

      listHtml = subjs.length === 0
        ? `<div class="card card-pad"><span class="secondary" style="font-size:14px;">Nu există absențe pe discipline pentru filtrul selectat.</span></div>`
        : `<div class="grid-two">${subjs.map((it) => {
            const isExp = state.expandedSubjects.has(it.subject);
            const normSub = normalizeSubject(it.subject);
            const details = isExp
              ? (s.dailyAbsences || [])
                  .filter((a) => normalizeSubject(a.subject) === normSub && (
                    state.absFilter === "all" ||
                    (state.absFilter === "unmotivated" && !a.isMotivated) ||
                    (state.absFilter === "motivated" && a.isMotivated)
                  ))
                  .sort((a, b) => (b.dateEpochDay || 0) - (a.dateEpochDay || 0))
              : [];

            return `
              <div class="card card-pad" style="cursor:pointer;" data-toggle-abs-sub="${esc(it.subject)}">
                <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;">
                  <span style="font-size:15.5px;font-weight:600;letter-spacing:-0.2px;">${esc(it.subject)}</span>
                  <span class="secondary" style="font-size:13.5px;font-weight:600;display:inline-flex;align-items:center;gap:4px;">${it.tot} total <span style="display:inline-block;transform:rotate(${isExp ? "-90deg" : "90deg"});transition:transform 0.18s ease;">›</span></span>
                </div>
                <div style="font-size:12.5px;margin-top:5px;">
                  <span class="${it.unmot > 0 ? "rose" : "muted"}" style="font-weight:600;">${it.unmot} ${it.unmot === 1 ? "nemotivată" : "nemotivate"}</span>
                  <span class="muted"> · </span>
                  <span class="secondary">${it.mot} ${it.mot === 1 ? "motivată" : "motivate"}</span>
                </div>
                <div class="progress-track" style="height:5px;margin-top:10px;">
                  ${it.unmot > 0 ? `<div class="progress-seg" style="width:${(it.unmot / it.tot) * 100}%;background:var(--red);"></div>` : ""}
                  ${it.mot > 0 ? `<div class="progress-seg" style="width:${(it.mot / it.tot) * 100}%;background:var(--text-tertiary);opacity:0.55;"></div>` : ""}
                </div>
                ${isExp ? `
                  <div class="hairline" style="margin:12px 0;"></div>
                  <div class="chips-flow" style="gap:7px;">
                    ${details.length === 0
                      ? `<span class="label-caption">Nu există detalii zilnice sincronizate.</span>`
                      : details.map((a) => {
                          const dIso = parseDisplayDateToIso(a.date);
                          return `
                            <span class="abs-lesson-pill ${a.isMotivated ? "motivated" : "unmotivated"}" ${dIso ? `data-jump="${esc(dIso)}|${esc(it.subject)}|0"` : ""}>
                              <span class="dot" style="background:${a.isMotivated ? "var(--text-tertiary)" : "var(--badge-abs-text)"};"></span>
                              ${esc(formatDisplayShort(a.date))} · Ora ${esc(a.periodNumber)}
                            </span>
                          `;
                        }).join("")
                    }
                  </div>
                ` : ""}
              </div>
            `;
          }).join("")}</div>`;
    }

    return `
      <div class="hero-summary card">
        <div class="hero-top">
          <div style="display:flex;align-items:center;gap:14px;">
            ${renderAttendanceRing(pres, 58)}
            <div>
              <div class="hero-label">Prezență semestrială</div>
              <div style="font-size:32px;font-weight:700;letter-spacing:-1px;line-height:1.1;margin-top:2px;">${pres}%</div>
            </div>
          </div>
          <div style="text-align:right;">
            <div style="font-size:17px;font-weight:700;letter-spacing:-0.3px;">${total} absențe</div>
            <div class="label-caption" style="margin-top:3px;">${unmot} nemot. · ${mot} mot.</div>
          </div>
        </div>
        <div class="progress-track" style="margin-top:16px;">
          <div class="progress-seg" style="width:${pres}%;background:var(--green);"></div>
          <div class="progress-seg" style="width:${motW}%;background:var(--text-tertiary);opacity:0.65;"></div>
          <div class="progress-seg" style="width:${unmotW}%;background:var(--red);"></div>
        </div>
        <div class="abs-filter-row">
          <button class="abs-filter-chip ${state.absFilter === "all" ? "active" : ""}" data-abs-filter="all">Toate · ${total}</button>
          <button class="abs-filter-chip ${state.absFilter === "unmotivated" ? "active unmot" : ""}" data-abs-filter="unmotivated">Nemot. · ${unmot}</button>
          <button class="abs-filter-chip ${state.absFilter === "motivated" ? "active" : ""}" data-abs-filter="motivated">Motivate · ${mot}</button>
        </div>
      </div>

      <div style="display:flex;align-items:center;gap:10px;">
        <div class="seg-trough" style="flex:1;">
          <button class="seg-btn ${!state.absViewBySubject ? "active" : ""}" data-abs-view="days">Pe zile</button>
          <button class="seg-btn ${state.absViewBySubject ? "active" : ""}" data-abs-view="subjects">Pe discipline</button>
        </div>
        ${!state.absViewBySubject ? `<button id="cycleAbsSort" class="glass-pill-btn">${ICONS.sort}${sortLabels[state.absSort]}</button>` : ""}
      </div>

      ${listHtml}
    `;
  }

  function renderMessages() {
    const msgs = state.snapshot?.messages || [];
    if (msgs.length === 0) {
      return `<div class="card card-pad"><span class="secondary" style="font-size:14px;">Nu ai niciun mesaj de la profesori.</span></div>`;
    }
    return `<div class="grid-two">${msgs.map((m) => {
      const dIso = parseRomanianDateToIso(m.date);
      return `
        <div class="card msg-card ${dIso ? "clickable" : ""}" ${dIso ? `data-jump="${esc(dIso)}|${esc(m.subject)}|1"` : ""}>
          <div class="msg-top">
            <div class="msg-prof">${esc(m.professor)}</div>
            ${m.date ? `<span class="msg-date">${esc(m.date)}</span>` : ""}
          </div>
          ${m.subject ? `<span class="msg-subject-pill">${esc(m.subject)}</span>` : ""}
          <div class="msg-body">${esc(m.text)}</div>
          ${dIso ? `<div class="msg-action">Deschide lecția (${formatIsoShort(dIso)}) ${ICONS.chevron}</div>` : ""}
        </div>
      `;
    }).join("")}</div>`;
  }

  function renderDossierModal() {
    if (!state.showDossier) return "";
    const p = state.snapshot?.profile || {};
    const opts = state.snapshot?.studentOptions || [];

    const isIos = /iPad|iPhone|iPod/.test(navigator.userAgent) && !window.MSStream;
    const isStandalone = window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;

    let installSection = "";
    if (!isStandalone) {
      if (deferredInstallPrompt) {
        installSection = `<button id="btnPwaInstall" class="btn-outline">Instalează aplicația pe dispozitiv</button>`;
      } else if (isIos) {
        installSection = `
          <div class="detail-block">
            <div class="detail-block-label">Instalare pe iPhone / iPad</div>
            <div class="detail-block-text" style="font-size:13.5px;color:var(--text-secondary);">
              În Safari, apasă butonul <b>Share</b>, apoi alege <b>Add to Home Screen</b>.
            </div>
          </div>
        `;
      }
    }

    const row = (lbl, val) => val
      ? `<div class="settings-row"><span class="settings-label">${lbl}</span><span class="settings-value">${esc(val)}</span></div>`
      : "";

    const infoRows = [
      row("Clasa", p.className),
      row("Diriginte", p.homeroomTeacher),
      row("Cod permanent", p.permanentCode),
      row("Data nașterii", p.birthDate),
      row("Adresa școlii", p.schoolAddress),
      row("Telefon", p.schoolPhone)
    ].filter(Boolean).join("");

    return `
      <div class="modal-backdrop" id="dossierBackdrop">
        <div class="modal-sheet">
          <div class="sheet-handle"></div>
          <div class="sheet-head">
            <div style="display:flex;align-items:center;gap:14px;min-width:0;">
              <span class="avatar-circle lg">${esc(p.initials || "AE")}</span>
              <div style="min-width:0;">
                <div class="sheet-title">${esc(p.fullName || "Elev")}</div>
                ${p.schoolName ? `<div class="sheet-subtitle">${esc(p.schoolName)}</div>` : ""}
              </div>
            </div>
            <button type="button" id="closeDossier" class="glass-icon-btn" style="width:34px;height:34px;" aria-label="Închide">${ICONS.close}</button>
          </div>

          ${opts.length > 1 ? `
            <div style="display:flex;flex-direction:column;gap:8px;">
              <div class="label-caption" style="padding-left:4px;">Schimbă elevul</div>
              <div style="display:flex;flex-direction:column;gap:6px;">
                ${opts.map((o) => `
                  <button type="button" class="student-chip ${o.isSelected ? "active" : ""}" style="width:100%;text-align:center;padding:10px 14px;" data-switch-student="${esc(o.switchUrl)}" data-student-id="${esc(o.id)}">${esc(formatStudentName(o.name))}</button>
                `).join("")}
              </div>
            </div>
          ` : ""}

          ${infoRows ? `<div class="settings-group">${infoRows}</div>` : ""}

          <div>
            <div class="label-caption" style="padding-left:4px;margin-bottom:8px;">Aspect</div>
            <div class="seg-trough">
              <button type="button" class="seg-btn ${state.theme === "system" ? "active" : ""}" data-theme="system">Sistem</button>
              <button type="button" class="seg-btn ${state.theme === "dark" ? "active" : ""}" data-theme="dark">Întunecat</button>
              <button type="button" class="seg-btn ${state.theme === "light" ? "active" : ""}" data-theme="light">Luminos</button>
            </div>
          </div>

          ${installSection}

          <a href="https://github.com/IliePapanaga/SIME-UI/releases/latest/download/Agenda.apk" target="_blank" rel="noopener" style="text-decoration:none;">
            <button type="button" class="btn-outline" style="display:flex;align-items:center;justify-content:center;gap:8px;">Descarcă aplicația Android (.apk) ${ICONS.external}</button>
          </a>

          ${(state.snapshot?.teachers?.length || 0) > 0 ? `
            <div style="display:flex;flex-direction:column;gap:8px;">
              <div class="label-caption" style="padding-left:4px;">Discipline și profesori</div>
              <div id="teacherList" class="settings-group">
                ${renderTeacherRows()}
              </div>
            </div>
          ` : ""}

          <div style="display:flex;flex-direction:column;gap:6px;padding-top:4px;">
            <button type="button" id="btnLogoutKeep" class="btn-outline">Deconectare (păstrează login rapid)</button>
            <button type="button" id="btnLogoutForget" class="btn-link-danger">Șterge datele și parola salvată</button>
          </div>
        </div>
      </div>
    `;
  }

  function renderTeacherRows() {
    const teachers = state.snapshot?.teachers || [];
    if (teachers.length === 0) {
      return `<div class="settings-row"><span class="label-caption">Niciun rezultat</span></div>`;
    }
    return teachers.map((t) => `
      <div class="settings-row">
        <span style="font-weight:500;color:var(--text-primary);">${esc(t.subject)}</span>
        <span class="settings-value" style="color:var(--text-secondary);font-weight:400;">${esc(t.teacherName)}</span>
      </div>
    `).join("");
  }

  function renderLessonModal() {
    const ld = state.lessonDetail;
    if (!ld) return "";
    const l = ld.lesson;
    const accentColor = getSubjectAccentColor(l.subject);
    const dateLabel = l.dateIso ? formatDayHeaderTitle(l.dateIso) : (l.dateDisplay || "");
    const metaPills = [
      l.periodNumber && (l.startTime || l.endTime)
        ? `Ora ${l.periodNumber} · ${esc(l.startTime)}–${esc(l.endTime)}`
        : (l.periodNumber ? `Ora ${l.periodNumber}` : ""),
      l.room ? `Cab. ${esc(l.room)}` : "",
      l.teacher ? esc(l.teacher) : ""
    ].filter(Boolean);

    let body = "";
    if (ld.loading) {
      body = `<div style="display:flex;align-items:center;justify-content:center;gap:10px;padding:30px 0;"><span class="spinner"></span><span class="secondary" style="font-size:14px;">Se încarcă detaliile...</span></div>`;
    } else if (ld.error) {
      body = `<div class="rose" style="font-size:14px;font-weight:500;">${esc(ld.error)}</div>`;
    } else if (ld.detail) {
      const d = ld.detail;
      const evalStr = String(d.evaluation || "").trim();
      const evalBadge = evalStr
        ? renderEvalTokens(evalStr, {
            isDescriptorSubject: isDescriptorOnlySubject(l.subject),
            prefix: "Evaluare: ",
            wrap: false
          })
        : "";
      const tags = [
        evalBadge,
        d.isSummative ? `<span class="eval-badge qualifier sm">Sumativă</span>` : "",
        d.isTeza ? `<span class="eval-badge descriptor sm">Teză</span>` : ""
      ].filter(Boolean).join("");

      const topicText = String(d.topic || "").trim();
      const hwText = String(d.homework || "").trim();
      const msgText = String(d.teacherMessage || "").trim();
      const dueShort = d.homeworkDueDate ? formatDisplayShort(d.homeworkDueDate) : "";

      body = `
        ${tags ? `<div class="chips-flow">${tags}</div>` : ""}
        <div class="lesson-detail-group">
          <div class="lesson-detail-row">
            <span class="lesson-detail-icon">${ICONS.book}</span>
            <div style="flex:1;min-width:0;">
              <div class="lesson-detail-head">
                <span class="detail-block-label" style="margin-bottom:0;">Subiectul lecției</span>
              </div>
              <div class="lesson-detail-body ${topicText ? "" : "is-empty"}">${esc(topicText || "Necompletat de profesor.")}</div>
            </div>
          </div>
          <div class="lesson-detail-row">
            <span class="lesson-detail-icon">${ICONS.task}</span>
            <div style="flex:1;min-width:0;">
              <div class="lesson-detail-head">
                <span class="detail-block-label" style="margin-bottom:0;">Temă pentru acasă</span>
                ${dueShort ? `<span class="lesson-due-pill">Pentru ${esc(dueShort)}</span>` : ""}
              </div>
              <div class="lesson-detail-body ${hwText ? "" : "is-empty"}">${esc(hwText || "Fără temă pentru acasă.")}</div>
            </div>
          </div>
          ${msgText ? `
            <div class="lesson-detail-row">
              <span class="lesson-detail-icon">${ICONS.note}</span>
              <div style="flex:1;min-width:0;">
                <div class="lesson-detail-head">
                  <span class="detail-block-label" style="margin-bottom:0;">Mesajul profesorului</span>
                </div>
                <div class="lesson-detail-body">${esc(msgText)}</div>
              </div>
            </div>
          ` : ""}
        </div>
        ${d.meetingLink ? `
          <a href="${esc(d.meetingLink)}" target="_blank" rel="noopener" style="text-decoration:none;">
            <button type="button" class="btn-primary" style="display:flex;align-items:center;justify-content:center;gap:8px;">Deschide lecția online ${ICONS.external}</button>
          </a>
        ` : ""}
      `;
    }

    return `
      <div class="modal-backdrop" id="lessonBackdrop">
        <div class="modal-sheet">
          <div class="sheet-handle"></div>
          <div class="sheet-head">
            <div class="lesson-modal-head-left">
              <span class="lesson-modal-accent" style="background:${accentColor};"></span>
              <div style="min-width:0;">
                <div class="sheet-title">${esc(l.subject)}</div>
                ${dateLabel ? `<div class="sheet-subtitle">${esc(dateLabel)}</div>` : ""}
              </div>
            </div>
            <button type="button" id="closeLesson" class="glass-icon-btn" style="width:34px;height:34px;" aria-label="Închide">${ICONS.close}</button>
          </div>
          ${metaPills.length > 0 ? `<div class="lesson-meta-strip">${metaPills.map((m) => `<span class="lesson-meta-pill">${m}</span>`).join("")}</div>` : ""}
          ${body}
        </div>
      </div>
    `;
  }

  let shellMounted = false;
  let lastShellProfileKey = null;
  let lastRenderedTab = null;

  function updateChrome(p, curTab) {
    const titleEl = document.getElementById("topbarTitle");
    if (titleEl && curTab) titleEl.textContent = curTab.label;

    const subEl = document.getElementById("topbarSubtitle");
    if (subEl) subEl.textContent = getTabSubtitle(p);

    document.querySelectorAll("[data-tab]").forEach((el) => {
      el.classList.toggle("active", el.getAttribute("data-tab") === state.tab);
    });

    const syncSlot = document.getElementById("syncTopSlot");
    if (syncSlot) {
      const nextSync = state.isSyncing
        ? `<span class="glass-icon-btn" aria-label="Se actualizează"><span class="spinner"></span></span>`
        : `<button class="glass-icon-btn" id="btnRefresh" title="Actualizează" aria-label="Actualizează">${ICONS.refresh}</button>`;
      if (syncSlot.getAttribute("data-busy") !== String(state.isSyncing)) {
        syncSlot.setAttribute("data-busy", String(state.isSyncing));
        syncSlot.innerHTML = nextSync;
      }
    }

    const sideRefresh = document.getElementById("sidebarRefresh");
    if (sideRefresh) {
      sideRefresh.disabled = state.isSyncing;
      sideRefresh.innerHTML = state.isSyncing ? `<span class="spinner" style="width:14px;height:14px;border-width:1.8px;"></span>` : ICONS.refresh;
      sideRefresh.title = state.isSyncing ? "Se actualizează..." : "Actualizează acum";
    }

    document.querySelectorAll(".student-chip").forEach((chip) => {
      chip.disabled = state.isSyncing;
    });

    const errSlot = document.getElementById("syncErrSlot");
    if (errSlot) {
      const errHtml = state.syncError
        ? `<div style="padding:0 16px;"><div class="sync-banner" id="dismissSyncErr"><span>${esc(state.syncError)}</span><span style="font-weight:600;opacity:0.85;">Închide</span></div></div>`
        : "";
      if (errSlot.getAttribute("data-err") !== String(state.syncError || "")) {
        errSlot.setAttribute("data-err", String(state.syncError || ""));
        errSlot.innerHTML = errHtml;
      }
    }
  }

  let loginMounted = false;

  function updateLoginDomInPlace() {
    document.querySelectorAll("[data-ut]").forEach((btn) => {
      const ut = Number(btn.getAttribute("data-ut"));
      btn.classList.toggle("active", ut === state.loginUserType);
    });
    const inpPass = document.getElementById("inpPass");
    if (inpPass) {
      const nextType = state.loginShowPassword ? "text" : "password";
      if (inpPass.type !== nextType) inpPass.type = nextType;
    }
    const togglePass = document.getElementById("togglePass");
    if (togglePass) {
      togglePass.textContent = state.loginShowPassword ? "Ascunde" : "Arată";
    }
    const errSlot = document.getElementById("loginErrorSlot");
    if (errSlot) {
      errSlot.innerHTML = state.loginError
        ? `<div class="rose" style="font-size:13px;">${esc(state.loginError)}</div>`
        : "";
    }
    const btnSubmit = document.getElementById("btnLoginSubmit");
    if (btnSubmit) {
      btnSubmit.disabled = state.loginLoading;
      btnSubmit.textContent = state.loginLoading
        ? "Se autentifică..."
        : (state.creds ? "Conectează-te" : "Autentificare");
    }
    const btnOneTap = document.getElementById("btnOneTap");
    if (btnOneTap) {
      btnOneTap.disabled = state.loginLoading;
      btnOneTap.textContent = state.loginLoading ? "Se conectează..." : "Continuă";
    }
  }

  function render({ part = "all" } = {}) {
    const root = document.getElementById("app");
    if (!root) return;

    if (!isLoggedIn()) {
      shellMounted = false;
      lastShellProfileKey = null;
      lastRenderedTab = null;
      const formExists = loginMounted && Boolean(document.getElementById("loginForm"));
      const hasSavedBox = Boolean(document.getElementById("savedCardBox"));
      if (!formExists || hasSavedBox !== Boolean(state.creds)) {
        root.innerHTML = renderLogin();
        loginMounted = true;
      } else {
        updateLoginDomInPlace();
      }
      return;
    }
    loginMounted = false;

    const p = state.snapshot.profile || {};
    const curTab = TABS.find((t) => t.id === state.tab) || TABS[0];
    const initials = p.initials || "AE";
    const dossierLabel = p.className || initials;
    const profileKey = `${p.fullName || ""}|${p.className || ""}|${p.shortName || ""}|${getActiveStudentId()}|${(state.snapshot?.studentOptions || []).length}`;

    if (!shellMounted || lastShellProfileKey !== profileKey) {
      root.innerHTML = `
        <div class="shell">
          <aside class="sidebar">
            <div class="sidebar-brand">
              <span class="brand-mark">${ICONS.brand}</span>
              <div style="min-width:0;">
                <div class="sidebar-title">Agenda</div>
                <div class="sidebar-sub">${esc(p.className ? `Clasa ${p.className}` : "SIME Moldova")}</div>
              </div>
            </div>
            <nav class="sidebar-nav" aria-label="Navigare principală">
              ${TABS.map((t) => `
                <button class="sidebar-btn ${state.tab === t.id ? "active" : ""}" data-tab="${t.id}">
                  ${t.icon}
                  <span>${t.label}</span>
                </button>
              `).join("")}
            </nav>
            <div class="sidebar-footer">
              <button class="sidebar-profile-btn" id="sidebarDossier">
                <span class="avatar-circle sm">${esc(initials)}</span>
                <div style="min-width:0;">
                  <div class="sidebar-profile-name">${esc(p.shortName || p.fullName || "Elev")}</div>
                  <div class="sidebar-profile-meta">Dosar și setări</div>
                </div>
              </button>
              <button class="sidebar-refresh-btn" id="sidebarRefresh" title="Actualizează acum" aria-label="Actualizează acum">${ICONS.refresh}</button>
            </div>
          </aside>

          <div class="main-column">
            <header class="topbar">
              <div class="topbar-inner">
                <div class="topbar-heading">
                  <div class="topbar-subtitle" id="topbarSubtitle">${esc(getTabSubtitle(p))}</div>
                  <div class="topbar-title" id="topbarTitle">${esc(curTab.label)}</div>
                </div>
                <div class="topbar-actions">
                  <span id="syncTopSlot" style="display:inline-flex;align-items:center;"></span>
                  <button class="glass-avatar-pill" id="btnDossier" aria-label="Dosar și setări">
                    <span class="avatar-circle">${esc(initials)}</span>
                    ${p.className ? `<span>${esc(dossierLabel)}</span>` : ""}
                  </button>
                </div>
              </div>
              <div id="studentBarSlot">${renderStudentSwitcherBar()}</div>
              <div id="syncErrSlot"></div>
            </header>

            <main class="content" id="tabContent"></main>
          </div>

          <nav class="bottom-nav" aria-label="Navigare rapidă">
            ${TABS.map((t) => `
              <button class="nav-btn ${state.tab === t.id ? "active" : ""}" data-tab="${t.id}">
                ${t.icon}
                <span>${t.label}</span>
              </button>
            `).join("")}
          </nav>
        </div>
        <div id="modalsRoot"></div>
      `;
      shellMounted = true;
      lastShellProfileKey = profileKey;
      part = "all";
    }

    updateChrome(p, curTab);

    const tabChanged = lastRenderedTab !== null && lastRenderedTab !== state.tab;

    if (part === "all" || part === "tab") {
      const container = document.getElementById("tabContent");
      if (container) {
        let html = "";
        if (state.tab === "home") html = renderHome();
        else if (state.tab === "schedule") html = renderSchedule();
        else if (state.tab === "grades") html = renderGrades();
        else if (state.tab === "absences") html = renderAbsences();
        else if (state.tab === "messages") html = renderMessages();
        container.innerHTML = html;
        if (tabChanged && container.classList) {
          container.classList.remove("tab-enter");
          void container.offsetWidth;
          container.classList.add("tab-enter");
        }
      }
      lastRenderedTab = state.tab;
      if (tabChanged && typeof window !== "undefined" && window.scrollTo) {
        window.scrollTo(0, 0);
      }
    }

    if (part === "all" || part === "modals") {
      const modalsRoot = document.getElementById("modalsRoot");
      if (modalsRoot) {
        modalsRoot.innerHTML = `${renderDossierModal()}${renderLessonModal()}`;
      }
    }

    if (state.tab === "schedule" && state.pendingScrollCenter) {
      state.pendingScrollCenter = false;
      const shouldCenter = (typeof window !== "undefined" && window.innerWidth < 1180) || state.scheduleLayout === "list";
      if (shouldCenter && typeof requestAnimationFrame === "function") {
        requestAnimationFrame(() => {
          const card = document.getElementById(`day-card-${state.selectedDateIso}`);
          if (card) {
            card.scrollIntoView({ behavior: "smooth", block: "center" });
          }
        });
      }
    }
  }

  function performLogout({ forgetCreds = false } = {}) {
    syncEpoch++;
    state.isSyncing = false;
    state.loginLoading = false;
    state.showDossier = false;
    state.lessonDetail = null;
    state.snapshot = null;
    state.sessionToken = null;
    state.syncError = null;
    state.loginError = null;
    state.loginUsername = "";
    state.loginPassword = "";
    state.simMarks = {};
    state.simQualifiers = {};
    state.simTezas = {};
    shellMounted = false;
    lastShellProfileKey = null;
    lastRenderedTab = null;
    loginMounted = false;
    eventsByDate = new Map();
    eventsById = new Map();
    clearLessonDetailsCache();
    saveJson(STORAGE_SNAPSHOT, null);
    saveJson(STORAGE_TOKEN, null);
    if (forgetCreds) {
      state.creds = null;
      saveJson(STORAGE_CREDS, null);
    }
    render({ part: "all" });
    if (typeof window !== "undefined" && window.scrollTo) {
      window.scrollTo(0, 0);
    }
  }

  function setupDelegatedEvents() {
    const root = document.getElementById("app");
    if (!root || root._agendaBound) return;
    root._agendaBound = true;

    root.addEventListener("input", (e) => {
      const t = e.target;
      if (!t) return;
      if (t.id === "inpUser") {
        state.loginUsername = t.value;
      } else if (t.id === "inpPass") {
        state.loginPassword = t.value;
      }
    });

    root.addEventListener("submit", (e) => {
      if (e.target && e.target.id === "loginForm") {
        e.preventDefault();
        const chk = document.getElementById("chkStay");
        const domUser = document.getElementById("inpUser")?.value ?? state.loginUsername;
        const domPass = document.getElementById("inpPass")?.value ?? state.loginPassword;
        state.loginUsername = domUser;
        state.loginPassword = domPass;
        handleLoginSubmit(domUser, domPass, state.loginUserType, chk ? chk.checked : true);
      }
    });

    root.addEventListener("click", async (e) => {
      const rawTarget = e.target;
      const target = rawTarget && typeof rawTarget.closest === "function"
        ? rawTarget
        : rawTarget?.parentElement;
      if (!target || typeof target.closest !== "function") return;

      if (target.closest("#btnLogoutKeep")) {
        e.preventDefault?.();
        e.stopPropagation?.();
        performLogout({ forgetCreds: false });
        return;
      }
      if (target.closest("#btnLogoutForget")) {
        e.preventDefault?.();
        e.stopPropagation?.();
        performLogout({ forgetCreds: true });
        return;
      }

      if (target.id === "dossierBackdrop" || target.closest("#closeDossier")) {
        state.showDossier = false;
        render({ part: "modals" });
        return;
      }
      if (target.id === "lessonBackdrop" || target.closest("#closeLesson")) {
        state.lessonDetail = null;
        render({ part: "modals" });
        return;
      }

      // Login actions
      if (target.closest("#togglePass")) {
        state.loginShowPassword = !state.loginShowPassword;
        render({ part: "all" });
        return;
      }
      if (target.closest("#btnOneTap") && state.creds) {
        handleLoginSubmit(state.creds.username, state.creds.password, state.creds.userType || 2, true);
        return;
      }
      const utBtn = target.closest("[data-ut]");
      if (utBtn) {
        state.loginUserType = Number(utBtn.getAttribute("data-ut"));
        render({ part: "all" });
        return;
      }

      // Navigation & Chrome
      const tabBtn = target.closest("[data-tab]");
      if (tabBtn) {
        const nextTab = tabBtn.getAttribute("data-tab");
        state.tab = nextTab;
        if (nextTab === "schedule") {
          state.selectedDateIso = todayIsoLocal();
          state.highlightedSubject = null;
          state.pendingScrollCenter = true;
        } else {
          state.highlightedSubject = null;
        }
        render({ part: "tab" });
        return;
      }
      if (target.closest("#btnRefresh") || target.closest("#sidebarRefresh")) {
        syncPortal({ silent: false });
        return;
      }
      if (target.closest("#btnDossier") || target.closest("#sidebarDossier")) {
        state.showDossier = true;
        render({ part: "modals" });
        return;
      }
      if (target.closest("#dismissSyncErr")) {
        state.syncError = null;
        render({ part: "chrome" });
        return;
      }

      // Schedule layout & navigation
      const layoutBtn = target.closest("[data-sched-layout]");
      if (layoutBtn) {
        state.scheduleLayout = layoutBtn.getAttribute("data-sched-layout");
        try { localStorage.setItem(STORAGE_SCHED_LAYOUT, state.scheduleLayout); } catch {}
        state.pendingScrollCenter = state.scheduleLayout === "list";
        render({ part: "tab" });
        return;
      }
      const dateBtn = target.closest("[data-select-date]");
      if (dateBtn) {
        state.selectedDateIso = dateBtn.getAttribute("data-select-date");
        state.highlightedSubject = null;
        state.pendingScrollCenter = true;
        render({ part: "tab" });
        return;
      }
      const jumpBtn = target.closest("[data-jump]");
      if (jumpBtn) {
        e.stopPropagation();
        const [dIso, subj, openFlag] = jumpBtn.getAttribute("data-jump").split("|");
        jumpToScheduleDate(dIso, subj || null, openFlag === "1");
        return;
      }
      const lessonRow = target.closest("[data-open-lesson]");
      if (lessonRow) {
        const lesson = eventsById.get(lessonRow.getAttribute("data-open-lesson"));
        if (lesson) openLessonDetail(lesson);
        return;
      }
      const hwRow = target.closest("[data-toggle-hw]");
      if (hwRow) {
        const id = hwRow.getAttribute("data-toggle-hw");
        if (state.hwDone.has(id)) state.hwDone.delete(id);
        else state.hwDone.add(id);
        saveJson(STORAGE_HW_DONE, [...state.hwDone]);
        render({ part: "tab" });
        return;
      }

      // Grades controls
      const semBtn = target.closest("[data-sem]");
      if (semBtn) {
        state.selectedSemester = Number(semBtn.getAttribute("data-sem"));
        render({ part: "tab" });
        return;
      }
      if (target.closest("#toggleSimBtn")) {
        state.isSimulatorMode = !state.isSimulatorMode;
        render({ part: "tab" });
        return;
      }
      const simNumBtn = target.closest("[data-add-sim-n]");
      if (simNumBtn) {
        const raw = simNumBtn.getAttribute("data-add-sim-n");
        const sep = raw.lastIndexOf("|");
        const sub = raw.slice(0, sep);
        const val = Number(raw.slice(sep + 1));
        state.simMarks[sub] = [...(state.simMarks[sub] || []), val];
        render({ part: "tab" });
        return;
      }
      const simTezaBtn = target.closest("[data-set-sim-t]");
      if (simTezaBtn) {
        if (!canSimulateTeza()) return;
        const raw = simTezaBtn.getAttribute("data-set-sim-t");
        const sep = raw.lastIndexOf("|");
        const sub = raw.slice(0, sep);
        const val = Number(raw.slice(sep + 1));
        if (state.simTezas[sub] === val) delete state.simTezas[sub];
        else state.simTezas[sub] = val;
        render({ part: "tab" });
        return;
      }
      const simQualBtn = target.closest("[data-add-sim-q]");
      if (simQualBtn) {
        const raw = simQualBtn.getAttribute("data-add-sim-q");
        const sep = raw.lastIndexOf("|");
        const sub = raw.slice(0, sep);
        const q = raw.slice(sep + 1);
        state.simQualifiers[sub] = [...(state.simQualifiers[sub] || []), q];
        render({ part: "tab" });
        return;
      }
      const popSimBtn = target.closest("[data-pop-sim]");
      if (popSimBtn) {
        const raw = popSimBtn.getAttribute("data-pop-sim");
        const sep = raw.lastIndexOf("|");
        const sub = raw.slice(0, sep);
        const kind = raw.slice(sep + 1);
        if (kind === "q") state.simQualifiers[sub] = (state.simQualifiers[sub] || []).slice(0, -1);
        else if (kind === "t") delete state.simTezas[sub];
        else state.simMarks[sub] = (state.simMarks[sub] || []).slice(0, -1);
        render({ part: "tab" });
        return;
      }
      const resetSimBtn = target.closest("[data-reset-sim]");
      if (resetSimBtn) {
        const sub = resetSimBtn.getAttribute("data-reset-sim");
        if (!sub) {
          state.simMarks = {};
          state.simQualifiers = {};
          state.simTezas = {};
        } else {
          delete state.simMarks[sub];
          delete state.simQualifiers[sub];
          delete state.simTezas[sub];
        }
        render({ part: "tab" });
        return;
      }

      // Absences controls
      const absFilterBtn = target.closest("[data-abs-filter]");
      if (absFilterBtn) {
        state.absFilter = absFilterBtn.getAttribute("data-abs-filter");
        render({ part: "tab" });
        return;
      }
      const absViewBtn = target.closest("[data-abs-view]");
      if (absViewBtn) {
        state.absViewBySubject = absViewBtn.getAttribute("data-abs-view") === "subjects";
        render({ part: "tab" });
        return;
      }
      if (target.closest("#cycleAbsSort")) {
        const order = ["newest", "oldest", "most"];
        state.absSort = order[(order.indexOf(state.absSort) + 1) % order.length];
        render({ part: "tab" });
        return;
      }
      const absSubCard = target.closest("[data-toggle-abs-sub]");
      if (absSubCard) {
        const sub = absSubCard.getAttribute("data-toggle-abs-sub");
        if (state.expandedSubjects.has(sub)) state.expandedSubjects.delete(sub);
        else state.expandedSubjects.add(sub);
        render({ part: "tab" });
        return;
      }

      // Dossier modal actions
      const switchBtn = target.closest("[data-switch-student]");
      if (switchBtn) {
        e.preventDefault?.();
        switchStudent(
          switchBtn.getAttribute("data-switch-student"),
          switchBtn.getAttribute("data-student-id") || ""
        );
        return;
      }
      const themeBtn = target.closest("button[data-theme]");
      if (themeBtn && root.contains(themeBtn)) {
        applyTheme(themeBtn.getAttribute("data-theme"));
        render({ part: "modals" });
        return;
      }
      if (target.closest("#btnPwaInstall") && deferredInstallPrompt) {
        deferredInstallPrompt.prompt();
        await deferredInstallPrompt.userChoice;
        deferredInstallPrompt = null;
        render({ part: "modals" });
        return;
      }
    });
  }

  setupDelegatedEvents();
  render({ part: "all" });
  if (isLoggedIn()) {
    const lastSync = Number(state.snapshot?.updatedAtMillis || 0);
    if (!lastSync || Date.now() - lastSync >= AUTO_SYNC_COOLDOWN_MS) {
      syncPortal({ silent: true });
    }
  }
})();
