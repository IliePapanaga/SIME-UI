const test = require("node:test");
const assert = require("node:assert/strict");

const { _internal } = require("../api/sime");
const { isMotivatedAbsence, parseMainPageData } = _internal;

function escapeHtmlAttr(str) {
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/"/g, "&quot;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
}

test("isMotivatedAbsence classifies RO and RU absence names accurately", () => {
  const motivatedCases = [
    "motivat",
    "Motivat",
    "motivată",
    "bolnav",
    "Bolnavă",
    "boală",
    "învoit",
    "scutit",
    "medical",
    "уважительная",
    "болезнь",
    "болен",
    "больничный"
  ];
  for (const label of motivatedCases) {
    assert.equal(isMotivatedAbsence(label), true, `Expected "${label}" to be motivated`);
  }

  const unmotivatedCases = [
    "nemotivat",
    "Nemotivată",
    "fără motiv",
    "неуважительная",
    ""
  ];
  for (const label of unmotivatedCases) {
    assert.equal(isMotivatedAbsence(label), false, `Expected "${label}" to be unmotivated`);
  }
});

test("parseMainPageData counts bolnav absences as motivated to match SIME totals", () => {
  const absences = [
    {
      monthYear: "November 2026",
      lessonDate: "10.11.2026",
      lessonOrderId: 1,
      discipliny: "Matematică",
      absenceName: "motivat",
      cumulativeAbsences: 1
    },
    {
      monthYear: "November 2026",
      lessonDate: "12.11.2026",
      lessonOrderId: 2,
      discipliny: "Biologie",
      absenceName: "bolnav",
      cumulativeAbsences: 2
    },
    {
      monthYear: "November 2026",
      lessonDate: "25.11.2026",
      lessonOrderId: 5,
      discipliny: "Dezvoltare personală",
      absenceName: "nemotivat",
      cumulativeAbsences: 3
    }
  ];

  const html = `
    <html><body>
      <input type="hidden" id="pInstance" value="12345">
      <input type="hidden" id="P1_MOTIVATED" value="2">
      <input type="hidden" id="P1_UNMOTIVATED" value="1">
      <input type="hidden" id="P1_TOTAL_ABSENCES1" value="3">
      <input type="hidden" id="P1_MOTIVATED2" value="0">
      <input type="hidden" id="P1_UNMOTIVATED2" value="0">
      <input type="hidden" id="P1_TOTAL_ABSENCES2" value="0">
      <input type="hidden" id="P1_JSON_ABSENCES" value="${escapeHtmlAttr(JSON.stringify(absences))}">
    </body></html>
  `;

  const snapshot = parseMainPageData(html, "", "", "[]", "");
  assert.equal(snapshot.dailyAbsences.length, 3);
  assert.equal(snapshot.dailyAbsences.filter((a) => a.isMotivated).length, 2);
  assert.equal(snapshot.dailyAbsences.filter((a) => !a.isMotivated).length, 1);

  const bolnav = snapshot.dailyAbsences.find((a) => a.absenceName === "bolnav");
  assert.ok(bolnav);
  assert.equal(bolnav.isMotivated, true);
  assert.equal(snapshot.cumulativeAbsences.sem1Motivated, 2);
  assert.equal(snapshot.cumulativeAbsences.sem1Unmotivated, 1);
  assert.equal(snapshot.cumulativeAbsences.sem1Total, 3);
});
