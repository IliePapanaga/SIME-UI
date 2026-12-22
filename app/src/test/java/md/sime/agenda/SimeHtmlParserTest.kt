package md.sime.agenda

import md.sime.agenda.data.LoginAcceptOutcome
import md.sime.agenda.data.SimeHtmlParser
import md.sime.agenda.model.GradeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimeHtmlParserTest {

    private val sampleMainPageHtml = """
        <html>
        <body>
        <input type="hidden" id="pInstance" value="25280474488139">
        <input type="hidden" id="P1_PRESENCE_PERCENT" value="78">
        <input type="hidden" id="P1_INSTITUTION_NAME" value="Instituția Publică Liceul Teoretic „Spiru Haret”">
        <input type="hidden" id="P1_ADDRESS" value="Maria Cebotari,53">
        <input type="hidden" id="P1_MOTIVATED" value="70">
        <input type="hidden" id="P1_UNMOTIVATED" value="6">
        <input type="hidden" id="P1_TOTAL_ABSENCES1" value="76">
        <input type="hidden" id="P1_MOTIVATED2" value="0">
        <input type="hidden" id="P1_UNMOTIVATED2" value="0">
        <input type="hidden" id="P1_TOTAL_ABSENCES2" value="0">
        <nav aria-label="Application">
          <div class="t-TreeNav">
            <ul>
              <li class="is-current"><a href="/ords/r/agenda/main/main-page?user_eleve_id=5BAC16690A8DA915E0630E206A0A4241&clear=1&session=25280474488139">PAPANAGA ILIE</a></li>
            </ul>
          </div>
        </nav>
        <div id="RegBadge"></div>
        <ul id="homework_list">
          <b>18.11.2026</b>
          <li><span>Limba engleză:</span> <span>Make a poster according to Ex. 16, p. 35.</span></li>
        </ul>
        <ul id="last3-eval">
          <li><span class="eval-date">17.11.2026</span> <span class="eval-discipline">Informatica:</span> <span class="grade">10</span></li>
          <li><span class="eval-date">12.11.2026</span> <span class="eval-discipline">Geografie:</span> <span class="grade">10</span></li>
          <li><span class="eval-date">09.11.2026</span> <span class="eval-discipline">Chimie:</span> <span class="grade">10</span></li>
        </ul>
        <div id="replacements">
          <div class="empty-replacements"><div class="empty-text">Nu există lecții înlocuite pentru perioada curentă</div></div>
        </div>
        <div id="dosarRegion">
          <div class="student-folder">
            <div id="student-name">PAPANAGA ILIE</div>
            <div class="student-info">
              <div class="info-item"><span><b>Data nașterii:</b> 20.07.2009</span></div>
              <div class="info-item"><span><b>Cod permanent:</b> EC05927108</span></div>
              <div class="info-item"><span><b>Clasa:</b> 11C</span></div>
              <div class="info-item"><span><b>Diriginte:</b> ȚÎGANAȘ ODETTA</span></div>
            </div>
          </div>
          <div id="R546889360489434893">
            <table>
              <tbody>
                <tr><td>Biologie</td><td>Țîganaș Odetta</td></tr>
                <tr><td>Chimie</td><td>Prunici Ludmila</td></tr>
              </tbody>
            </table>
          </div>
        </div>
        <table id="report_table_sem1">
          <tbody>
            <tr><td headers="DISCIPLINA">Biologie</td><td headers="LISTA_EVALUATION1">10, 10</td><td headers="TEZA1"></td><td headers="MED_SEM1"></td></tr>
            <tr><td headers="DISCIPLINA">Chimie</td><td headers="LISTA_EVALUATION1">10, 9, 10, 10</td><td headers="TEZA1"></td><td headers="MED_SEM1"></td></tr>
            <tr><td headers="DISCIPLINA">Geografie</td><td headers="LISTA_EVALUATION1">9, 10</td><td headers="TEZA1"></td><td headers="MED_SEM1"></td></tr>
            <tr><td headers="DISCIPLINA">Educație fizică</td><td headers="LISTA_EVALUATION1">Foarte bine</td><td headers="TEZA1"></td><td headers="MED_SEM1"></td></tr>
          </tbody>
        </table>
        <div id="custom-tabs-blue">
          <div role="tabpanel">
            <div class="absence-report-container">
              <div class="month-card">
                <div class="month-header"><h2>Octombrie 2026</h2></div>
                <div class="month-content">
                  <div class="absence-field highlight">
                    <div class="field-group"><span class="field-title">Data lecției:</span><span class="field-value">05.10.2026</span></div>
                    <div class="field-group"><span class="field-title">Lecția:</span><span class="field-value">2</span></div>
                    <div class="field-group"><span class="field-title">Disciplina:</span><span class="field-value">Fizica. Astronomia</span></div>
                    <div class="field-group"><span class="field-title">Absență:</span><span class="field-value motivat">motivat</span></div>
                    <div class="field-group"><span class="field-title">Absențecumulative:</span><span class="field-value">54</span></div>
                  </div>
                </div>
              </div>
              <div class="month-card">
                <div class="month-header"><h2>Noiembrie 2026</h2></div>
                <div class="month-content">
                  <div class="absence-field highlight">
                    <div class="field-group"><span class="field-title">Data lecției:</span><span class="field-value">06.11.2026</span></div>
                    <div class="field-group"><span class="field-title">Lecția:</span><span class="field-value">1</span></div>
                    <div class="field-group"><span class="field-title">Disciplina:</span><span class="field-value">Limba engleză</span></div>
                    <div class="field-group"><span class="field-title">Absență:</span><span class="field-value">nemotivat</span></div>
                    <div class="field-group"><span class="field-title">Absențecumulative:</span><span class="field-value">61</span></div>
                  </div>
                </div>
              </div>
            </div>
          </div>
          <div role="tabpanel">
            <table aria-label="Discipline școlare">
              <tbody>
                <tr><td>Limba engleză Semestru Motivate Nemotivate Total Semestrul 1 13 2 15 Semestrul 2 0 0 0</td></tr>
                <tr><td>Matematică Semestru Motivate Nemotivate Total Semestrul 1 14 0 14 Semestrul 2 0 0 0</td></tr>
              </tbody>
            </table>
          </div>
        </div>
        <div id="messageContainer">
          <div class="card">
            <div class="card-header"><span class="date">6 octombrie 2026</span><span class="from">Prof. Rubanov-Cazacu Angela</span></div>
            <div class="card-discipline">Limba engleză</div>
            <div class="card-text">Dear student! Try to be more active during English Classes.</div>
          </div>
        </div>
        </body>
        </html>
    """.trimIndent()

    @Test
    fun parseMainPage_extractsAllSectionsAccurately() {
        val snap = SimeHtmlParser.parseMainPage(sampleMainPageHtml)

        assertEquals("25280474488139", snap.sessionId)
        assertEquals("PAPANAGA ILIE", snap.profile.fullName)
        assertEquals("11C", snap.profile.className)
        assertEquals("EC05927108", snap.profile.permanentCode)
        assertEquals(78, snap.presencePercent)
        assertFalse(snap.hasReplacements)

        assertEquals(1, snap.homeworkItems.size)
        assertEquals("Limba engleză", snap.homeworkItems[0].subject)
        assertEquals("18.11.2026", snap.homeworkItems[0].date)

        assertEquals(3, snap.recentEvaluations.size)
        assertEquals(4, snap.sem1Grades.size)

        val chimie = snap.sem1Grades.first { it.subject == "Chimie" }
        assertEquals(listOf(10, 9, 10, 10), chimie.numericGrades)
        assertEquals(9.75, chimie.liveAverage!!, 0.001)
        // Last Chimie 10 should already be matched to 09.11.2026 from #last3-eval
        assertEquals("2026-11-09", chimie.datedGrades.last().dateIso)

        val pe = snap.sem1Grades.first { it.subject == "Educație fizică" }
        assertEquals(listOf("Foarte bine"), pe.qualifiers)
        assertNull(pe.liveAverage)

        assertEquals(2, snap.dailyAbsences.size)
        assertEquals("2", snap.dailyAbsences[0].periodNumber)
        assertEquals("1", snap.dailyAbsences[1].periodNumber)
        assertTrue(snap.dailyAbsences[0].isMotivated)
        assertFalse(snap.dailyAbsences[1].isMotivated)
        assertEquals(76, snap.cumulativeAbsences.sem1Total)

        assertEquals(2, snap.subjectAbsences.size)
        assertEquals(15, snap.subjectAbsences[0].sem1Total)

        assertEquals(1, snap.messages.size)
        assertEquals("Prof. Rubanov-Cazacu Angela", snap.messages[0].professor)
        assertEquals(2, snap.teachers.size)
    }

    @Test
    fun parseCalendarEventsJson_extractsLessonCardsGradesAndAbsences() {
        val json = """
            [
              {
                "start": "2026-11-09T10:20:00",
                "end": "2026-11-09T11:05:00",
                "title": "<div class=\"lesson-card\"><div class=\"lesson-left\"><div class=\"lesson-order\">3</div><div class=\"lesson-time\"><span>10:20</span><span>11:05</span></div></div><div class=\"lesson-right\"><div class=\"lesson-line1\"><span class=\"lesson-text-wrap\">Chimie</span><span class=\"lesson-room\">105</span></div><div class=\"lesson-line2\"><span class=\"lesson-teacher\">Prunici Ludmila</span><span class=\"lesson-grade\">10</span></div></div></div>",
                "url": "javascript:apex.theme42.dialog('\\u002Fords\\u002Fr\\u002Fagenda\\u002Fmain\\u002Fcalendar-info?p19_orar_id=ABC&p19_lesson_date=09.11.2026',{title:'Detalii'})"
              },
              {
                "start": "2026-11-13T13:25:00",
                "end": "2026-11-13T14:10:00",
                "title": "<div class=\"lesson-card\"><div class=\"lesson-left\"><div class=\"lesson-order\">6</div><div class=\"lesson-time\"><span>13:25</span><span>14:10</span></div></div><div class=\"lesson-right\"><div class=\"lesson-line1\"><span class=\"lesson-text-wrap\">Limba engleză</span><span class=\"lesson-room\">014</span></div><div class=\"lesson-line2\"><span class=\"lesson-teacher\">Rubanov-Cazacu Angela</span><span class=\"lesson-grade\">a</span></div><div class=\"lesson-line3\"><span class=\"lesson-homework\">Read handout</span></div></div></div>",
                "url": ""
              }
            ]
        """.trimIndent()

        val events = SimeHtmlParser.parseCalendarEventsJson(json)
        assertEquals(2, events.size)

        val chem = events[0]
        assertEquals("2026-11-09", chem.dateIso)
        assertEquals("09.11.2026", chem.dateDisplay)
        assertEquals(3, chem.periodNumber)
        assertEquals("10:20", chem.startTime)
        assertEquals("Chimie", chem.subject)
        assertEquals("105", chem.room)
        assertEquals(10, chem.numericGrade)
        assertFalse(chem.isAbsent)
        assertNotNull(chem.detailUrl)
        assertTrue(chem.detailUrl!!.startsWith("https://agenda.sime.md/ords/r/agenda/main/calendar-info"))

        val eng = events[1]
        assertTrue(eng.isAbsent)
        assertNull(eng.numericGrade)
        assertEquals("Read handout", eng.homeworkSnippet)
        assertEquals(GradeCalculator.normalizeSubject("Educaţie"), GradeCalculator.normalizeSubject("Educație"))
    }

    @Test
    fun parseCalendarEventsJson_andLessonDetail_handleCompositeAbsenceAndGrade() {
        val json = """
            [
              {
                "start": "2026-11-06T12:30:00",
                "end": "2026-11-06T13:15:00",
                "title": "<div class=\"lesson-card\"><div class=\"lesson-left\"><div class=\"lesson-order\">5</div><div class=\"lesson-time\"><span>12:30</span><span>13:15</span></div></div><div class=\"lesson-right\"><div class=\"lesson-line1\"><span class=\"lesson-text-wrap\">Biologie</span></div><div class=\"lesson-line2\"><span class=\"lesson-teacher\">Prof. X</span><span class=\"lesson-grade\">a/10</span></div></div></div>",
                "url": ""
              }
            ]
        """.trimIndent()

        val events = SimeHtmlParser.parseCalendarEventsJson(json)
        assertEquals(1, events.size)
        val bio = events[0]
        assertTrue(bio.isAbsent)
        assertEquals(10, bio.numericGrade)
        assertEquals("a/10", bio.badgeText)

        val detailHtml = """
            <div class="lesson-view">
              <div class="lesson-hero-badge">5</div>
              <div class="lesson-hero-title">Biologie</div>
              <div class="lesson-hero-date"><span>06.11.2026</span></div>
              <div class="card-section">
                <h3>Mesajul profesorului</h3>
                <p class="lesson-text">Nota / absență</p>
                <span class="evaluation-badge">a/10</span>
              </div>
            </div>
        """.trimIndent()
        val detail = SimeHtmlParser.parseLessonDetailPage(detailHtml)
        assertEquals("a/10", detail.evaluation)

        val mergedJson = """
            [
              {
                "start": "2026-11-06T12:30:00",
                "end": "2026-11-06T13:15:00",
                "title": "<div class=\"lesson-card\"><div class=\"lesson-left\"><div class=\"lesson-order\">5</div><div class=\"lesson-time\"><span>12:30</span><span>13:15</span></div></div><div class=\"lesson-right\"><div class=\"lesson-line1\"><span class=\"lesson-text-wrap\">Biologie</span></div><div class=\"lesson-line2\"><span class=\"lesson-teacher\">Prof. X</span><span class=\"lesson-grade\">10</span></div></div></div>",
                "url": ""
              },
              {
                "start": "2026-11-06T12:30:00",
                "end": "2026-11-06T13:15:00",
                "title": "<div class=\"lesson-card\"><div class=\"lesson-left\"><div class=\"lesson-order\">5</div><div class=\"lesson-time\"><span>12:30</span><span>13:15</span></div></div><div class=\"lesson-right\"><div class=\"lesson-line1\"><span class=\"lesson-text-wrap\">Biologie</span></div><div class=\"lesson-line2\"><span class=\"lesson-teacher\">Prof. X</span><span class=\"lesson-grade\">a</span></div></div></div>",
                "url": ""
              }
            ]
        """.trimIndent()
        val mergedEvents = SimeHtmlParser.parseCalendarEventsJson(mergedJson)
        assertEquals(1, mergedEvents.size)
        assertTrue(mergedEvents[0].isAbsent)
        assertEquals(10, mergedEvents[0].numericGrade)
        assertEquals("10/a", mergedEvents[0].badgeText)
    }

    @Test
    fun parseMainPage_extractsTezaAndNormalizesNbsp() {
        val html = """
            <html>
            <body>
            <input type="hidden" id="pInstance" value="1">
            <table id="report_table_sem1">
              <tbody>
                <tr><td headers="DISCIPLINA">Matematică</td><td headers="LISTA_EVALUATION1">9, 10, 10, 10</td><td headers="TEZA1">10</td><td headers="MED_SEM1">&nbsp;</td></tr>
                <tr><td headers="DISCIPLINA">Informatica</td><td headers="LISTA_EVALUATION1"></td><td headers="TEZA1">&nbsp;9&nbsp;</td><td headers="MED_SEM1">9</td></tr>
                <tr><td headers="DISCIPLINA">Chimie</td><td headers="LISTA_EVALUATION1">10</td><td headers="TEZA1">&nbsp;</td><td headers="MED_SEM1"></td></tr>
              </tbody>
            </table>
            </body>
            </html>
        """.trimIndent()

        val snap = SimeHtmlParser.parseMainPage(html)
        val math = snap.sem1Grades.first { it.subject == "Matematică" }
        assertEquals(10, math.teza)
        assertEquals("10", math.tezaRaw)
        assertNull(math.officialAverage)
        assertEquals(9.87, math.liveAverage!!, 0.0001)

        val info = snap.sem1Grades.first { it.subject == "Informatica" }
        assertTrue(info.datedGrades.isEmpty())
        assertEquals(9, info.teza)
        assertEquals("9", info.tezaRaw)
        assertEquals("9", info.officialAverage)
        assertEquals(9.0, info.liveAverage!!, 0.0001)

        val chem = snap.sem1Grades.first { it.subject == "Chimie" }
        assertNull(chem.teza)
        assertNull(chem.tezaRaw)
        assertNull(chem.officialAverage)
        assertEquals(10.0, chem.liveAverage!!, 0.0001)
    }

    @Test
    fun parseMainPage_parsesRawHttpHiddenInputsAndAjaxFragments() {
        val rawHttpMainHtml = """
            <html>
            <body>
            <input type="hidden" id="pInstance" value="99887766">
            <input type="hidden" id="P1_ELEVE" value="PAPANAGA ILIE">
            <input type="hidden" id="P1_CLASS_NAME" value="11C">
            <input type="hidden" id="P1_PRESENCE_PERCENT" value="92">
            <input type="hidden" id="P1_HOMEWORK" value="&lt;b&gt;21.12.2026&lt;/b&gt;&lt;li&gt;&lt;span&gt;Fizica:&lt;/span&gt; &lt;span&gt;Ex. 5, pag. 40&lt;/span&gt;&lt;/li&gt;">
            <input type="hidden" id="P1_LAST_3_EVAL_LIST" value="[{&quot;EVAL_DATE&quot;:&quot;18.12.2026&quot;,&quot;DISCIPLINY_NAME&quot;:&quot;Fizica&quot;,&quot;EVALUATION&quot;:&quot;10&quot;}]">
            <input type="hidden" id="P1_JSON_ABSENCES" value="[{&quot;lessonDate&quot;:&quot;10.12.2026&quot;,&quot;absenceName&quot;:&quot;Motivat&quot;,&quot;lessonOrderId&quot;:2,&quot;discipliny&quot;:&quot;Matematică&quot;,&quot;cumulativeAbsences&quot;:3,&quot;monthYear&quot;:&quot;Decembrie 2026&quot;},{&quot;lessonDate&quot;:&quot;11.12.2026&quot;,&quot;absenceName&quot;:&quot;Nemotivat&quot;,&quot;lessonOrderId&quot;:4,&quot;discipliny&quot;:&quot;Chimie&quot;,&quot;cumulativeAbsences&quot;:4,&quot;monthYear&quot;:&quot;Decembrie 2026&quot;}]">
            <nav aria-label="Application">
              <div class="t-TreeNav">
                <ul>
                  <li><a href="/ords/r/agenda/main/main-page?user_eleve_id=OTHER123">PAPANAGA MARIA</a></li>
                  <li><a href="/ords/r/agenda/main/main-page?user_eleve_id=ILIE456">PAPANAGA ILIE</a></li>
                </ul>
              </div>
            </nav>
            <div id="RegBadge"></div>
            <ul id="homework_list"></ul>
            <ul id="last3-eval"></ul>
            <table><tbody><tr><td>Unrelated</td><td>Noise</td></tr></tbody></table>
            <table id="report_table_abs-region">
              <tbody>
                <tr><td>Matematică Semestru Motivate Nemotivate Total Semestrul 1 5 1 6 Semestrul 2 0 0 0</td></tr>
              </tbody>
            </table>
            <table id="report_table_R546889360489434893">
              <tbody>
                <tr><td>Fizica</td><td>Prof. Țurcan M.</td></tr>
              </tbody>
            </table>
            </body>
            </html>
        """.trimIndent()

        val reusitaAjaxHtml = """
            <div id="sem1">
              <table class="t-Report-report">
                <tbody>
                  <tr><td headers="DISCIPLINA">Fizica</td><td headers="LISTA_EVALUATION1">10, 9</td><td headers="TEZA1">10</td><td headers="MED_SEM1">&nbsp;</td></tr>
                </tbody>
              </table>
            </div>
            <div id="sem2">
              <table class="t-Report-report">
                <tbody>
                  <tr><td headers="DISCIPLINA">Chimie</td><td headers="LISTA_EVALUATION2">10</td><td headers="TEZA2"></td><td headers="MED_SEM2">10</td></tr>
                </tbody>
              </table>
            </div>
        """.trimIndent()

        val mesajeAjaxHtml = """
            <div class="card">
              <div class="card-header"><span class="date">19 decembrie 2026</span><span class="from">Prof. Țurcan M.</span></div>
              <div class="card-discipline">Fizica</div>
              <div class="card-text">Pregătiți laboratorul.</div>
            </div>
        """.trimIndent()

        val snap = SimeHtmlParser.parseMainPage(
            html = rawHttpMainHtml,
            reusitaHtml = reusitaAjaxHtml,
            mesajeHtml = mesajeAjaxHtml
        )

        assertEquals("99887766", snap.sessionId)
        assertEquals(92, snap.presencePercent)

        // Student option fallback when is-current is absent
        assertEquals(2, snap.studentOptions.size)
        assertFalse(snap.studentOptions[0].isSelected)
        assertTrue(snap.studentOptions[1].isSelected)
        assertEquals("ILIE456", snap.studentOptions[1].id)

        // Homework from P1_HOMEWORK hidden input
        assertEquals(1, snap.homeworkItems.size)
        assertEquals("21.12.2026", snap.homeworkItems[0].date)
        assertEquals("Fizica", snap.homeworkItems[0].subject)
        assertEquals("Ex. 5, pag. 40", snap.homeworkItems[0].text)

        // Recent evaluations from P1_LAST_3_EVAL_LIST JSON array
        assertEquals(1, snap.recentEvaluations.size)
        assertEquals("18.12.2026", snap.recentEvaluations[0].date)
        assertEquals("Fizica", snap.recentEvaluations[0].subject)
        assertEquals("10", snap.recentEvaluations[0].grade)

        // Combined sem1/sem2 AJAX tables without #report_table_sem1 ID
        assertEquals(1, snap.sem1Grades.size)
        assertEquals(10, snap.sem1Grades[0].teza)
        assertEquals(9.75, snap.sem1Grades[0].liveAverage!!, 0.001)
        assertEquals(1, snap.sem2Grades.size)
        assertEquals("Chimie", snap.sem2Grades[0].subject)

        // Absences from P1_JSON_ABSENCES + #report_table_abs-region
        assertEquals(2, snap.dailyAbsences.size)
        assertTrue(snap.dailyAbsences[0].isMotivated)
        assertEquals("2", snap.dailyAbsences[0].periodNumber)
        assertFalse(snap.dailyAbsences[1].isMotivated)
        assertEquals("4", snap.dailyAbsences[1].periodNumber)
        assertEquals(1, snap.subjectAbsences.size)
        assertEquals(6, snap.subjectAbsences[0].sem1Total)

        // Teachers strictly from #report_table_R546889360489434893 (not unrelated table)
        assertEquals(1, snap.teachers.size)
        assertEquals("Fizica", snap.teachers[0].subject)
        assertEquals("Prof. Țurcan M.", snap.teachers[0].teacherName)

        // Messages from raw AJAX fragment without #messageContainer wrapper
        assertEquals(1, snap.messages.size)
        assertEquals("Prof. Țurcan M.", snap.messages[0].professor)
        assertEquals("Pregătiți laboratorul.", snap.messages[0].text)
    }

    @Test
    fun extractApexContextAndLoginHelpers_workOnRepresentativeHtml() {
        val mainHtml = """
            <html><body>
              <input type="hidden" name="p_instance" value="123456789">
              <input type="hidden" id="pContext" value="agenda:main:main-page">
              <input type="hidden" id="pSalt" value="SALT123">
              <input type="hidden" id="pPageItemsProtected" value="PROT_VAL">
              <input type="hidden" id="P1_ELEVE_ID" value="ELEVE99">
              <input type="hidden" data-for="P1_ELEVE_ID" value="CK_ELEVE">
              <input type="hidden" id="P1_STUDY_YEAR" value="2026">
              <script>
                apex.widget.report.init("sem1", "SEM1\u002FAJAX\u003D1");
                apex.widget.report.init("sem2", "SEM2\u0026AJAX\u003D2");
                var cfg = {"ajaxIdentifier":"UkVHSU9OIFRZUEV-fjU0Njg4NjE2\u002Fabc\u003D"};
              </script>
            </body></html>
        """.trimIndent()

        val ctx = SimeHtmlParser.extractMainPageApexContext(mainHtml)
        assertEquals("123456789", ctx.pInstance)
        assertEquals("agenda:main:main-page", ctx.pContext)
        assertEquals("SALT123", ctx.pSalt)
        assertEquals("PROT_VAL", ctx.pProtected)
        assertEquals("ELEVE99", ctx.eleveId)
        assertEquals("CK_ELEVE", ctx.eleveChecksum)
        assertEquals("SEM1/AJAX=1", ctx.sem1Ajax)
        assertEquals("SEM2&AJAX=2", ctx.sem2Ajax)
        assertEquals("UkVHSU9OIFRZUEV-fjU0Njg4NjE2/abc=", ctx.calAjax)
        assertEquals(2026, ctx.studyYearStart)

        val publicHtml = """
            <a href="javascript:apex.navigation.dialog('\u002Fords\u002Fr\u002Fagenda\u002Fmain\u002Flogin_desktop?p101_user_type=2&amp;cs=ABC\u0026session\u003D1')">Elev</a>
        """.trimIndent()
        val dlgUrl = SimeHtmlParser.extractLoginDialogUrl(publicHtml, apexCode = 2)
        assertEquals("/ords/r/agenda/main/login_desktop?p101_user_type=2&cs=ABC&session=1", dlgUrl)
        assertNull(SimeHtmlParser.extractLoginDialogUrl(publicHtml, apexCode = 1))

        val dialogHtml = """
            <html><body>
              <input type="hidden" id="pInstance" value="5555">
              <input type="hidden" id="pPageSubmissionId" value="SUB99">
              <input type="hidden" id="pContext" value="agenda:main:login">
              <input type="hidden" id="pSalt" value="DLG_SALT">
              <input type="hidden" id="pPageItemsProtected" value="DLG_PROT">
              <input type="hidden" id="P101_USER_TYPE" value="2">
              <input type="hidden" data-for="P101_USER_TYPE" value="CK_UT">
              <input type="hidden" id="P101_USER_TYPE_NAME" value="Elev">
              <input type="hidden" data-for="P101_USER_TYPE_NAME" value="CK_UTN">
            </body></html>
        """.trimIndent()
        val form = SimeHtmlParser.extractLoginDialogForm(dialogHtml)
        assertNotNull(form)
        assertEquals("5555", form!!.pInstance)
        assertEquals("SUB99", form.pSubmissionId)
        assertEquals("2", form.userTypeValue)
        assertEquals("CK_UT", form.userTypeChecksum)
        assertEquals("Elev", form.userTypeNameValue)
        assertEquals("CK_UTN", form.userTypeNameChecksum)

        // Base64 redirect success
        val b64 = java.util.Base64.getEncoder().encodeToString("/ords/r/agenda/main/main-page?session=5555".toByteArray())
        val okOutcome = SimeHtmlParser.parseLoginAcceptResponse("""{"redirectURL":"javascript:location.href=atob('$b64')"}""")
        assertEquals(LoginAcceptOutcome.Success("/ords/r/agenda/main/main-page?session=5555"), okOutcome)

        // Auth error JSON
        val errOutcome = SimeHtmlParser.parseLoginAcceptResponse("""{"errors":[{"message":"<b>Parolă incorectă</b>"}]}""")
        assertEquals(LoginAcceptOutcome.AuthError("Parolă incorectă"), errOutcome)

        // Malformed JSON
        val badOutcome = SimeHtmlParser.parseLoginAcceptResponse("<html>oops</html>")
        assertTrue(badOutcome is LoginAcceptOutcome.InvalidResponse)
    }

    @Test
    fun parseDailyAbsences_treatsBolnavAndMedicalVariantsAsMotivated() {
        val motivatedNames = listOf(
            "motivat", "Motivat", "motivată", "bolnav", "Bolnavă",
            "boală", "învoit", "scutit", "medical",
            "уважительная", "болезнь", "болен", "больничный"
        )
        motivatedNames.forEach { name ->
            assertTrue("Expected '$name' to be motivated", SimeHtmlParser.isMotivatedAbsenceName(name))
        }
        val unmotivatedNames = listOf("nemotivat", "Nemotivată", "fără motiv", "неуважительная", "")
        unmotivatedNames.forEach { name ->
            assertFalse("Expected '$name' to be unmotivated", SimeHtmlParser.isMotivatedAbsenceName(name))
        }

        // DOM branch
        val domHtml = """
            <html><body>
              <input type="hidden" id="pInstance" value="1">
              <div class="absence-report-container">
                <div class="month-card">
                  <div class="month-header"><h2>Noiembrie 2026</h2></div>
                  <div class="absence-field">
                    <div class="field-group"><span class="field-title">Data lecției:</span><span class="field-value">12.11.2026</span></div>
                    <div class="field-group"><span class="field-title">Lecția:</span><span class="field-value">2</span></div>
                    <div class="field-group"><span class="field-title">Disciplina:</span><span class="field-value">Biologie</span></div>
                    <div class="field-group"><span class="field-title">Absență:</span><span class="field-value bolnav">bolnav</span></div>
                  </div>
                  <div class="absence-field">
                    <div class="field-group"><span class="field-title">Data lecției:</span><span class="field-value">25.11.2026</span></div>
                    <div class="field-group"><span class="field-title">Lecția:</span><span class="field-value">5</span></div>
                    <div class="field-group"><span class="field-title">Disciplina:</span><span class="field-value">Dezvoltare personală</span></div>
                    <div class="field-group"><span class="field-title">Absență:</span><span class="field-value nemotivat">nemotivat</span></div>
                  </div>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        val domSnap = SimeHtmlParser.parseMainPage(domHtml)
        assertEquals(2, domSnap.dailyAbsences.size)
        assertTrue(domSnap.dailyAbsences[0].isMotivated)
        assertFalse(domSnap.dailyAbsences[1].isMotivated)

        // JSON branch
        val jsonHtml = """
            <html><body>
              <input type="hidden" id="pInstance" value="2">
              <input type="hidden" id="P1_JSON_ABSENCES" value="[{&quot;lessonDate&quot;:&quot;12.11.2026&quot;,&quot;absenceName&quot;:&quot;bolnav&quot;,&quot;lessonOrderId&quot;:2,&quot;discipliny&quot;:&quot;Biologie&quot;,&quot;cumulativeAbsences&quot;:1,&quot;monthYear&quot;:&quot;November 2026&quot;},{&quot;lessonDate&quot;:&quot;25.11.2026&quot;,&quot;absenceName&quot;:&quot;nemotivat&quot;,&quot;lessonOrderId&quot;:5,&quot;discipliny&quot;:&quot;Dezvoltare personală&quot;,&quot;cumulativeAbsences&quot;:2,&quot;monthYear&quot;:&quot;November 2026&quot;}]">
            </body></html>
        """.trimIndent()
        val jsonSnap = SimeHtmlParser.parseMainPage(jsonHtml)
        assertEquals(2, jsonSnap.dailyAbsences.size)
        assertTrue(jsonSnap.dailyAbsences[0].isMotivated)
        assertFalse(jsonSnap.dailyAbsences[1].isMotivated)
    }
}
