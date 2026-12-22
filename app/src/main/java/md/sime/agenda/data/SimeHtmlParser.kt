package md.sime.agenda.data

import md.sime.agenda.model.CumulativeAbsences
import md.sime.agenda.model.DailyAbsence
import md.sime.agenda.model.DatedGrade
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.model.HomeworkItem
import md.sime.agenda.model.LessonDetail
import md.sime.agenda.model.LessonEvent
import md.sime.agenda.model.PortalSnapshot
import md.sime.agenda.model.RecentEvaluation
import md.sime.agenda.model.StudentOption
import md.sime.agenda.model.StudentProfile
import md.sime.agenda.model.SubjectAbsenceSummary
import md.sime.agenda.model.SubjectGrades
import md.sime.agenda.model.SubjectTeacher
import md.sime.agenda.model.TeacherMessage
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.time.LocalDate
import java.util.Base64

data class MainPageApexContext(
    val pInstance: String,
    val pContext: String,
    val pSalt: String,
    val pProtected: String,
    val eleveId: String,
    val eleveChecksum: String,
    val sem1Ajax: String,
    val sem2Ajax: String,
    val calAjax: String,
    val studyYearStart: Int
)

data class LoginDialogForm(
    val pInstance: String,
    val pSubmissionId: String,
    val pContext: String,
    val pSalt: String,
    val pProtected: String,
    val userTypeValue: String,
    val userTypeChecksum: String,
    val userTypeNameValue: String,
    val userTypeNameChecksum: String
)

sealed class LoginAcceptOutcome {
    data class Success(val redirectPath: String) : LoginAcceptOutcome()
    data class AuthError(val message: String) : LoginAcceptOutcome()
    data class InvalidResponse(val reason: String) : LoginAcceptOutcome()
}

object SimeHtmlParser {

    fun parseMainPage(
        html: String,
        reusitaHtml: String? = null,
        dosarHtml: String? = null,
        absenteHtml: String? = null,
        mesajeHtml: String? = null
    ): PortalSnapshot {
        val doc = Jsoup.parse(html)
        val reusitaDoc = if (!reusitaHtml.isNullOrBlank()) Jsoup.parseBodyFragment(reusitaHtml) else doc
        val dosarDoc = if (!dosarHtml.isNullOrBlank()) Jsoup.parseBodyFragment(dosarHtml) else doc
        val absenteDoc = if (!absenteHtml.isNullOrBlank()) Jsoup.parseBodyFragment(absenteHtml) else doc
        val mesajeDoc = if (!mesajeHtml.isNullOrBlank()) Jsoup.parseBodyFragment(mesajeHtml) else doc

        val sessionId = doc.selectFirst("#pInstance")?.attr("value")?.trim().orEmpty()
        val profile = parseStudentProfile(doc, dosarDoc)
        val studentOptions = parseStudentOptions(doc, profile.fullName)
        val presencePercent = parsePresencePercent(doc)
        val homework = parseHomework(doc)
        val recentEvals = parseRecentEvaluations(doc)
        val (replacementsText, hasReplacements) = parseReplacements(doc)

        val sem1Raw = parseSemesterGrades(reusitaDoc, "#report_table_sem1", semester = 1)
        val sem2Raw = parseSemesterGrades(reusitaDoc, "#report_table_sem2", semester = 2)

        val sem1Enriched = GradeCalculator.enrichGradesWithDates(sem1Raw, recentEvals, emptyList())
        val sem2Enriched = GradeCalculator.enrichGradesWithDates(sem2Raw, recentEvals, emptyList())

        val dailyAbsences = parseDailyAbsences(doc, absenteDoc)
        val subjectAbsences = parseSubjectAbsences(doc, absenteDoc)
        val cumulativeAbsences = parseCumulativeAbsences(doc, absenteDoc, dailyAbsences, subjectAbsences)
        val messages = parseMessages(mesajeDoc)
        val teachers = parseTeachers(doc, dosarDoc, hasSeparateDosarHtml = !dosarHtml.isNullOrBlank())

        return PortalSnapshot(
            updatedAtMillis = System.currentTimeMillis(),
            sessionId = sessionId,
            profile = profile,
            studentOptions = studentOptions,
            presencePercent = presencePercent,
            homeworkItems = homework,
            recentEvaluations = recentEvals,
            replacementsText = replacementsText,
            hasReplacements = hasReplacements,
            sem1Grades = sem1Enriched,
            sem2Grades = sem2Enriched,
            dailyAbsences = dailyAbsences,
            subjectAbsences = subjectAbsences,
            cumulativeAbsences = cumulativeAbsences,
            messages = messages,
            teachers = teachers
        )
    }

    private fun parseStudentProfile(doc: Document, dosarDoc: Document): StudentProfile {
        val fullName = dosarDoc.selectFirst("#student-name")?.text()?.trim()
            ?: doc.selectFirst("#student-name")?.text()?.trim()
            ?: hiddenValue(doc, "P1_ELEVE")
        val shortName = doc.selectFirst(".t-Header-nav .student-name-short, .user-name, .student-pill")
            ?.text()?.trim().orEmpty()
            .ifBlank { toTitleCase(fullName) }

        val infoMap = mutableMapOf<String, String>()
        dosarDoc.select(".info-item").ifEmpty { doc.select("#dosarRegion .info-item") }.forEach { item ->
            val label = item.selectFirst("b")?.text()?.trim()?.removeSuffix(":")?.lowercase().orEmpty()
            val fullText = item.text().trim()
            val value = fullText.substringAfter(":", "").trim()
            if (label.isNotEmpty() && value.isNotEmpty()) {
                infoMap[label] = value
            }
        }

        val birthDate = infoMap.entries.firstOrNull { it.key.contains("nașter") || it.key.contains("naster") }?.value
            ?: hiddenValue(doc, "P1_BIRTH_DATE")
        val permanentCode = infoMap.entries.firstOrNull { it.key.contains("cod") }?.value
            ?: hiddenValue(doc, "P1_ELEVE_UK")
        val className = infoMap.entries.firstOrNull { it.key.contains("clas") }?.value
            ?: hiddenValue(doc, "P1_CLASS_NAME")
        val homeroomTeacher = infoMap.entries.firstOrNull { it.key.contains("dirig") }?.value
            ?: hiddenValue(doc, "P1_DIRIGINTE")

        val schoolName = hiddenValue(doc, "P1_INSTITUTION_NAME").ifBlank {
            doc.selectFirst("footer .t-Footer-version, .t-Footer-body, footer")?.text()
                ?.lines()?.firstOrNull { it.isNotBlank() && !it.contains("Contacte", ignoreCase = true) }
                ?.trim().orEmpty()
        }

        val initials = fullName.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "AE" }

        return StudentProfile(
            fullName = fullName,
            shortName = shortName.ifBlank { fullName },
            initials = initials,
            birthDate = birthDate,
            permanentCode = permanentCode,
            className = className,
            homeroomTeacher = homeroomTeacher,
            schoolName = schoolName,
            schoolAddress = hiddenValue(doc, "P1_ADDRESS"),
            schoolPhone = hiddenValue(doc, "P1_PHONE"),
            schoolWebsite = hiddenValue(doc, "P1_WEBSITE"),
            schoolDirector = hiddenValue(doc, "P1_DIRECTOR")
        )
    }

    fun parseStudentOptionsFromHtml(html: String, fullName: String = ""): List<StudentOption> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html)
        val resolvedName = fullName.ifBlank {
            doc.selectFirst("#student-name")?.text()?.trim() ?: hiddenValue(doc, "P1_ELEVE")
        }
        return parseStudentOptions(doc, resolvedName)
    }

    private fun parseStudentOptions(doc: Document, fullName: String = ""): List<StudentOption> {
        val seenIds = HashSet<String>()
        val options = doc.select("#t_TreeNav a, .t-TreeNav a, nav[aria-label='Application'] a").mapNotNull { link ->
            val href = link.attr("href").trim()
            val name = link.text().replace(Regex("\\[.*?]"), "").trim()
            if (name.isBlank() || href.isBlank()) return@mapNotNull null
            val id = extractUserEleveId(href) ?: name
            if (!seenIds.add(id)) return@mapNotNull null
            val li = link.closest("li")
            val selected = li?.hasClass("is-current") == true ||
                li?.attr("data-current")?.equals("true", ignoreCase = true) == true ||
                link.attr("aria-selected") == "true"
            StudentOption(id = id, name = name, switchUrl = href, isSelected = selected)
        }.toMutableList()

        if (options.isNotEmpty() && options.none { it.isSelected }) {
            val normFull = fullName.replace(Regex("\\s+"), " ").trim().lowercase()
            val matchIdx = when {
                normFull.isNotBlank() -> options.indexOfFirst {
                    it.name.replace(Regex("\\s+"), " ").trim().lowercase() == normFull
                }
                else -> -1
            }.let { idx -> if (idx >= 0) idx else if (options.size == 1) 0 else -1 }
            if (matchIdx >= 0) {
                options[matchIdx] = options[matchIdx].copy(isSelected = true)
            }
        }
        return options
    }

    private fun parsePresencePercent(doc: Document): Int {
        val hidden = hiddenValue(doc, "P1_PRESENCE_PERCENT").replace("%", "").trim().toIntOrNull()
        if (hidden != null) return hidden
        val styleWidth = doc.selectFirst(".presence-fill")?.attr("style").orEmpty()
        Regex("width\\s*:\\s*(\\d+)%").find(styleWidth)?.groupValues?.get(1)?.toIntOrNull()?.let {
            return it
        }
        val text = doc.selectFirst("#grades")?.text().orEmpty()
        return Regex("Prezență\\s*:\\s*(\\d+)%").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private fun parseHomework(doc: Document): List<HomeworkItem> {
        val domList = doc.selectFirst("#homework_list")
        val container = if (domList != null && domList.select("li").isNotEmpty()) {
            domList
        } else {
            val rawHidden = hiddenValue(doc, "P1_HOMEWORK")
            if (rawHidden.isBlank()) return emptyList()
            val frag = Jsoup.parseBodyFragment(rawHidden)
            frag.selectFirst("ul") ?: frag.body()
        }
        val items = mutableListOf<HomeworkItem>()
        var currentDate = ""
        container.children().forEach { child ->
            when (child.tagName().lowercase()) {
                "b", "strong" -> currentDate = child.text().trim()
                "li" -> {
                    val spans = child.select("span")
                    val subject: String
                    val text: String
                    if (spans.size >= 2) {
                        subject = spans[0].text().trim().removeSuffix(":").trim()
                        text = spans.drop(1).joinToString(" ") { it.text().trim() }.trim()
                    } else {
                        val raw = child.text().trim()
                        subject = raw.substringBefore(":", "").trim()
                        text = raw.substringAfter(":", raw).trim()
                    }
                    if (subject.isNotBlank() || text.isNotBlank()) {
                        val id = "${currentDate}_${subject}_${text.hashCode()}"
                        items.add(HomeworkItem(id = id, date = currentDate, subject = subject, text = text))
                    }
                }
            }
        }
        return items
    }

    private fun parseRecentEvaluations(doc: Document): List<RecentEvaluation> {
        val domItems = doc.select("#last3-eval li")
        if (domItems.isNotEmpty()) {
            return domItems.mapNotNull { li ->
                val date = li.selectFirst(".eval-date")?.text()?.trim().orEmpty()
                val subject = li.selectFirst(".eval-discipline")?.text()?.trim()?.removeSuffix(":")?.trim().orEmpty()
                val grade = li.selectFirst(".grade")?.text()?.trim().orEmpty()
                if (subject.isBlank() && grade.isBlank()) null
                else RecentEvaluation(date = date, subject = subject, grade = grade)
            }
        }

        val rawHidden = hiddenValue(doc, "P1_LAST_3_EVAL_LIST").trim()
        if (rawHidden.isBlank()) return emptyList()
        if (rawHidden.startsWith("[")) {
            return runCatching {
                val arr = JSONArray(rawHidden)
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val date = item.optString("EVAL_DATE")
                            .ifBlank { item.optString("evalDate") }
                            .ifBlank { item.optString("date") }
                            .trim()
                        val subject = item.optString("DISCIPLINY_NAME")
                            .ifBlank { item.optString("discipline") }
                            .ifBlank { item.optString("subject") }
                            .trim()
                        val grade = item.optString("EVALUATION")
                            .ifBlank { item.optString("grade") }
                            .trim()
                        if (subject.isNotBlank() || grade.isNotBlank()) {
                            add(RecentEvaluation(date = date, subject = subject, grade = grade))
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        return Jsoup.parseBodyFragment(rawHidden).select("li").mapNotNull { li ->
            val date = li.selectFirst(".eval-date")?.text()?.trim().orEmpty()
            val subject = li.selectFirst(".eval-discipline")?.text()?.trim()?.removeSuffix(":")?.trim().orEmpty()
            val grade = li.selectFirst(".grade")?.text()?.trim().orEmpty()
            if (subject.isBlank() && grade.isBlank()) null
            else RecentEvaluation(date = date, subject = subject, grade = grade)
        }
    }

    private fun parseReplacements(doc: Document): Pair<String, Boolean> {
        val container = doc.selectFirst("#replacements") ?: return "" to false
        val empty = container.selectFirst(".empty-replacements")
        return if (empty != null) {
            empty.text().trim() to false
        } else {
            val txt = container.text().trim()
            txt to txt.isNotBlank()
        }
    }

    private fun parseSemesterGrades(
        doc: Document,
        tableSelector: String,
        semester: Int
    ): List<SubjectGrades> {
        val table = doc.selectFirst(tableSelector)
            ?: doc.selectFirst("#sem$semester table.t-Report-report, #report_sem$semester table, #sem$semester table")
            ?: return emptyList()
        return table.select("tbody tr").mapNotNull { row ->
            val subject = row.selectFirst("td[headers='DISCIPLINA']")?.text()?.trim()
                ?: row.select("td").getOrNull(0)?.text()?.trim()
                ?: return@mapNotNull null
            if (subject.isBlank()) return@mapNotNull null

            val listaCell = row.selectFirst("td[headers^='LISTA_EVALUATION']")
                ?: row.select("td").getOrNull(1)
            val tezaCell = row.selectFirst("td[headers^='TEZA']")
                ?: row.select("td").getOrNull(2)
            val medCell = row.selectFirst("td[headers^='MED_SEM']")
                ?: row.select("td").getOrNull(3)

            val rawGradesText = listaCell?.text()?.trim().orEmpty()
            val entries = if (rawGradesText.isBlank()) emptyList()
            else rawGradesText.split(",").map { it.trim() }.filter { it.isNotBlank() }

            val numericGrades = mutableListOf<Int>()
            val qualifiers = mutableListOf<String>()
            val datedGrades = entries.mapIndexed { idx, token ->
                val num = token.toIntOrNull()
                if (num != null) {
                    numericGrades.add(num)
                } else {
                    qualifiers.add(token)
                }
                DatedGrade(
                    id = "s${semester}_${subject}_${idx}_$token",
                    numericValue = num,
                    rawText = token
                )
            }

            val tezaRaw = tezaCell?.text()?.replace('\u00A0', ' ')?.trim()?.takeIf { it.isNotBlank() }
            val teza = tezaRaw?.toIntOrNull()
            val officialAvg = medCell?.text()?.replace('\u00A0', ' ')?.trim()?.takeIf { it.isNotBlank() }
            val liveAvg = if (GradeCalculator.isDescriptorOnlySubject(subject)) {
                null
            } else {
                GradeCalculator.calculateSubjectAverage(numericGrades, teza)
            }

            SubjectGrades(
                semester = semester,
                subject = subject,
                rawEntries = entries,
                datedGrades = datedGrades,
                numericGrades = numericGrades,
                qualifiers = qualifiers,
                teza = teza,
                tezaRaw = tezaRaw,
                officialAverage = officialAvg,
                liveAverage = liveAvg
            )
        }
    }

    internal fun isMotivatedAbsenceName(rawName: String?): Boolean {
        val norm = GradeCalculator.normalizeSubject(rawName.orEmpty())
        if (norm.isBlank()) return false
        if (norm.contains("nemotivat") || norm.contains("fara motiv") || norm.contains("неуваж")) {
            return false
        }
        return norm.contains("motivat") ||
            norm.contains("bolnav") ||
            norm.contains("boal") ||
            norm.contains("invoit") ||
            norm.contains("scutit") ||
            norm.contains("medical") ||
            norm.contains("уваж") ||
            norm.contains("болезн") ||
            norm.contains("болен") ||
            norm.contains("больн")
    }

    private fun parseDailyAbsences(doc: Document, absenteDoc: Document): List<DailyAbsence> {
        val results = mutableListOf<DailyAbsence>()
        absenteDoc.select(".absence-report-container .month-card").forEach { card ->
            val monthTitle = card.selectFirst(".month-header h2")?.text()?.trim().orEmpty()
            card.select(".absence-field").forEach { field ->
                val map = mutableMapOf<String, Element>()
                field.select(".field-group").forEach { group ->
                    val title = group.selectFirst(".field-title")?.text()?.trim()
                        ?.removeSuffix(":")?.lowercase().orEmpty()
                    val valEl = group.selectFirst(".field-value")
                    if (title.isNotBlank() && valEl != null) {
                        map[title] = valEl
                    }
                }
                val date = map.entries.firstOrNull { it.key.contains("data") }?.value?.text()?.trim().orEmpty()
                val lesson = map.entries.firstOrNull {
                    it.key.contains("lec") && !it.key.contains("data")
                }?.value?.text()?.trim().orEmpty()
                val discipline = map.entries.firstOrNull { it.key.contains("disciplin") }?.value?.text()?.trim().orEmpty()
                val absenceEl = map.entries.firstOrNull { it.key == "absență" || it.key == "absenta" }?.value
                val absenceText = absenceEl?.text()?.trim().orEmpty()
                val isMotivated = when {
                    absenceEl?.hasClass("nemotivat") == true -> false
                    absenceEl?.hasClass("motivat") == true || absenceEl?.hasClass("bolnav") == true -> true
                    else -> isMotivatedAbsenceName(absenceText)
                }
                val cumulative = map.entries.firstOrNull { it.key.contains("cumulativ") }
                    ?.value?.text()?.trim()?.toIntOrNull() ?: 0

                if (date.isNotBlank() || discipline.isNotBlank()) {
                    results.add(
                        DailyAbsence(
                            date = date,
                            dateEpochDay = GradeCalculator.parseDisplayDateToEpochDay(date),
                            periodNumber = lesson,
                            subject = discipline,
                            isMotivated = isMotivated,
                            cumulativeCount = cumulative,
                            monthTitle = monthTitle
                        )
                    )
                }
            }
        }
        if (results.isNotEmpty()) return results

        val absJsonRaw = hiddenValue(doc, "P1_JSON_ABSENCES")
            .ifBlank { hiddenValue(absenteDoc, "P1_JSON_ABSENCES") }
            .trim()
        if (!absJsonRaw.startsWith("[")) return results

        return runCatching {
            val arr = JSONArray(absJsonRaw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val date = obj.optString("lessonDate").trim()
                    val isMotivated = isMotivatedAbsenceName(obj.optString("absenceName"))
                    val periodNumber = obj.opt("lessonOrderId")
                        ?.toString()
                        ?.takeUnless { it == "null" }
                        ?.trim()
                        .orEmpty()
                    val subject = obj.optString("discipliny").trim()
                    val cumulative = obj.optInt("cumulativeAbsences", 0)
                    val monthTitle = obj.optString("monthYear").trim()
                    if (date.isNotBlank() || subject.isNotBlank()) {
                        add(
                            DailyAbsence(
                                date = date,
                                dateEpochDay = GradeCalculator.parseDisplayDateToEpochDay(date),
                                periodNumber = periodNumber,
                                subject = subject,
                                isMotivated = isMotivated,
                                cumulativeCount = cumulative,
                                monthTitle = monthTitle
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseSubjectAbsences(doc: Document, absenteDoc: Document): List<SubjectAbsenceSummary> {
        val outerTable = absenteDoc.selectFirst("#report_table_abs-region")
            ?: doc.selectFirst("#report_table_abs-region")
            ?: run {
                val tabPanel = absenteDoc.select("[role='tabpanel']").getOrNull(1)
                    ?: absenteDoc.selectFirst("#R988934330764996473")
                    ?: absenteDoc
                tabPanel.selectFirst("table[aria-label='Discipline școlare']")
                    ?: tabPanel.selectFirst("table.t-Report-report, table")
            }
            ?: return emptyList()

        val summaries = mutableListOf<SubjectAbsenceSummary>()

        val rows = outerTable.select("> tbody > tr")
            .ifEmpty { outerTable.select("tbody tr") }
            .ifEmpty { outerTable.select("tr") }
        val seenSubjects = mutableSetOf<String>()
        rows.forEach { tr ->
            val text = tr.text().replace("\\s+".toRegex(), " ").trim()
            if (!text.contains("Semestrul 1", ignoreCase = true)) return@forEach

            val subject = text.substringBefore("Semestru", "").trim()
            if (subject.isBlank() || !seenSubjects.add(subject)) return@forEach

            val sem1Match = Regex("Semestrul\\s*1\\s+(\\d+)\\s+(\\d+)\\s+(\\d+)").find(text)
            val sem2Match = Regex("Semestrul\\s*2\\s+(\\d+)\\s+(\\d+)\\s+(\\d+)").find(text)
            if (sem1Match != null) {
                summaries.add(
                    SubjectAbsenceSummary(
                        subject = subject,
                        sem1Motivated = sem1Match.groupValues[1].toIntOrNull() ?: 0,
                        sem1Unmotivated = sem1Match.groupValues[2].toIntOrNull() ?: 0,
                        sem1Total = sem1Match.groupValues[3].toIntOrNull() ?: 0,
                        sem2Motivated = sem2Match?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                        sem2Unmotivated = sem2Match?.groupValues?.get(2)?.toIntOrNull() ?: 0,
                        sem2Total = sem2Match?.groupValues?.get(3)?.toIntOrNull() ?: 0
                    )
                )
            }
        }
        return summaries
    }

    private fun parseCumulativeAbsences(
        doc: Document,
        absenteDoc: Document,
        dailyAbsences: List<DailyAbsence>,
        subjectAbsences: List<SubjectAbsenceSummary>
    ): CumulativeAbsences {
        val m1 = hiddenValue(doc, "P1_MOTIVATED").toIntOrNull()
        val u1 = hiddenValue(doc, "P1_UNMOTIVATED").toIntOrNull()
        val t1 = hiddenValue(doc, "P1_TOTAL_ABSENCES1").toIntOrNull()
        val m2 = hiddenValue(doc, "P1_MOTIVATED2").toIntOrNull()
        val u2 = hiddenValue(doc, "P1_UNMOTIVATED2").toIntOrNull()
        val t2 = hiddenValue(doc, "P1_TOTAL_ABSENCES2").toIntOrNull()

        if (m1 != null || u1 != null || t1 != null) {
            val mot1 = m1 ?: 0
            val unmot1 = u1 ?: 0
            val mot2 = m2 ?: 0
            val unmot2 = u2 ?: 0
            return CumulativeAbsences(
                sem1Motivated = mot1,
                sem1Unmotivated = unmot1,
                sem1Total = t1 ?: (mot1 + unmot1),
                sem2Motivated = mot2,
                sem2Unmotivated = unmot2,
                sem2Total = t2 ?: (mot2 + unmot2)
            )
        }

        val summaryCardText = absenteDoc.selectFirst("#custom-tabs-blue")?.text()
            ?: absenteDoc.text()
        val motMatch = Regex("Motivate\\s+(\\d+)\\s+(\\d+)").find(summaryCardText)
        val unmotMatch = Regex("Nemotivate\\s+(\\d+)\\s+(\\d+)").find(summaryCardText)
        val totMatch = Regex("Total\\s+(\\d+)\\s+(\\d+)").find(summaryCardText)
        if (motMatch != null && unmotMatch != null && totMatch != null) {
            return CumulativeAbsences(
                sem1Motivated = motMatch.groupValues[1].toIntOrNull() ?: 0,
                sem2Motivated = motMatch.groupValues[2].toIntOrNull() ?: 0,
                sem1Unmotivated = unmotMatch.groupValues[1].toIntOrNull() ?: 0,
                sem2Unmotivated = unmotMatch.groupValues[2].toIntOrNull() ?: 0,
                sem1Total = totMatch.groupValues[1].toIntOrNull() ?: 0,
                sem2Total = totMatch.groupValues[2].toIntOrNull() ?: 0
            )
        }

        if (subjectAbsences.isNotEmpty()) {
            return CumulativeAbsences(
                sem1Motivated = subjectAbsences.sumOf { it.sem1Motivated },
                sem1Unmotivated = subjectAbsences.sumOf { it.sem1Unmotivated },
                sem1Total = subjectAbsences.sumOf { it.sem1Total },
                sem2Motivated = subjectAbsences.sumOf { it.sem2Motivated },
                sem2Unmotivated = subjectAbsences.sumOf { it.sem2Unmotivated },
                sem2Total = subjectAbsences.sumOf { it.sem2Total }
            )
        }

        val mot = dailyAbsences.count { it.isMotivated }
        val unmot = dailyAbsences.count { !it.isMotivated }
        return CumulativeAbsences(
            sem1Motivated = mot,
            sem1Unmotivated = unmot,
            sem1Total = mot + unmot
        )
    }

    private fun parseMessages(doc: Document): List<TeacherMessage> {
        val container = doc.selectFirst("#messageContainer") ?: doc
        return container.select(".card").mapNotNull { card ->
            val date = card.selectFirst(".date")?.text()?.trim().orEmpty()
            val prof = card.selectFirst(".from")?.text()?.trim().orEmpty()
            val subject = card.selectFirst(".card-discipline")?.text()?.trim().orEmpty()
            val text = card.selectFirst(".card-text")?.text()?.trim().orEmpty()
            if (prof.isBlank() && text.isBlank()) return@mapNotNull null
            val id = "${date}_${prof}_${subject}_${text.hashCode()}"
            TeacherMessage(
                id = id,
                date = date,
                professor = prof,
                subject = subject,
                text = text
            )
        }
    }

    private fun parseTeachers(
        doc: Document,
        dosarDoc: Document,
        hasSeparateDosarHtml: Boolean
    ): List<SubjectTeacher> {
        val table = dosarDoc.selectFirst("#report_table_R546889360489434893")
            ?: doc.selectFirst("#report_table_R546889360489434893")
            ?: dosarDoc.selectFirst("#R546889360489434893 table")
            ?: doc.selectFirst("#R546889360489434893 table")
            ?: (if (hasSeparateDosarHtml) dosarDoc.selectFirst("table") else null)
            ?: return emptyList()
        return table.select("tbody tr").mapNotNull { row ->
            val cells = row.select("td")
            if (cells.size < 2) return@mapNotNull null
            val subject = cells[0].text().trim()
            val teacher = cells[1].text().trim()
            if (subject.isBlank() && teacher.isBlank()) null
            else SubjectTeacher(subject = subject, teacherName = teacher)
        }
    }

    private fun hasCatalogIdParam(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return Regex("[?&]p19_catalog_id=[^&]+").containsMatchIn(url)
    }

    private fun mergeLessonEvents(prev: LessonEvent, next: LessonEvent): LessonEvent {
        val prevHasCatalog = hasCatalogIdParam(prev.detailUrl)
        val nextHasCatalog = hasCatalogIdParam(next.detailUrl)
        val mergedDetailUrl = if (nextHasCatalog && !prevHasCatalog) {
            next.detailUrl
        } else {
            prev.detailUrl ?: next.detailUrl
        }
        val mergedTokens = LinkedHashMap<String, String>()
        (GradeCalculator.parseEvaluationTokens(prev.badgeText) +
            GradeCalculator.parseEvaluationTokens(next.badgeText)).forEach { tok ->
            mergedTokens.putIfAbsent(tok.lowercase(), tok)
        }
        val mergedBadgeText = mergedTokens.values.takeIf { it.isNotEmpty() }?.joinToString("/")
        return prev.copy(
            startTime = prev.startTime.ifBlank { next.startTime },
            endTime = prev.endTime.ifBlank { next.endTime },
            room = prev.room ?: next.room,
            teacher = prev.teacher.ifBlank { next.teacher },
            homeworkSnippet = prev.homeworkSnippet ?: next.homeworkSnippet,
            badgeText = mergedBadgeText,
            numericGrade = prev.numericGrade ?: next.numericGrade,
            isAbsent = prev.isAbsent || next.isAbsent,
            detailUrl = mergedDetailUrl
        )
    }

    fun parseCalendarEventsJson(jsonArrayStr: String): List<LessonEvent> {
        val trimmed = jsonArrayStr.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val array = JSONArray(trimmed)
        val eventsById = LinkedHashMap<String, LessonEvent>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val start = obj.optString("start")
            val end = obj.optString("end")
            val titleHtml = obj.optString("title")
            val rawUrl = obj.optString("url")

            val dateIso = start.substringBefore("T")
            val dateParts = dateIso.split("-")
            val dateDisplay = if (dateParts.size == 3) {
                "${dateParts[2]}.${dateParts[1]}.${dateParts[0]}"
            } else {
                dateIso
            }

            val cardDoc = Jsoup.parseBodyFragment(titleHtml)
            val order = cardDoc.selectFirst(".lesson-order")?.text()?.trim()?.toIntOrNull() ?: (i + 1)
            val times = cardDoc.select(".lesson-time span").map { it.text().trim() }
            val startTime = times.getOrNull(0) ?: start.substringAfter("T", "").take(5)
            val endTime = times.getOrNull(1) ?: end.substringAfter("T", "").take(5)
            val subject = cardDoc.selectFirst(".lesson-text-wrap")?.text()?.trim().orEmpty()
            val room = cardDoc.selectFirst(".lesson-room")?.text()?.trim()?.takeIf { it.isNotBlank() }
            val teacher = cardDoc.selectFirst(".lesson-teacher")?.text()?.trim().orEmpty()
            val homework = cardDoc.selectFirst(".lesson-homework")?.text()?.trim()?.takeIf { it.isNotBlank() }
            val gradeBadge = cardDoc.selectFirst(".lesson-grade")?.text()?.trim()?.takeIf { it.isNotBlank() }
            val badgeTokens = GradeCalculator.parseEvaluationTokens(gradeBadge)
            val numericGrade = badgeTokens.firstNotNullOfOrNull { it.toIntOrNull() }
            val isAbsent = badgeTokens.any { GradeCalculator.isAbsentToken(it) }

            val detailUrl = extractDialogUrl(rawUrl)
            val id = "${dateIso}_${order}_$subject"
            val event = LessonEvent(
                id = id,
                dateIso = dateIso,
                dateDisplay = dateDisplay,
                periodNumber = order,
                startTime = startTime,
                endTime = endTime,
                subject = subject,
                room = room,
                teacher = teacher,
                homeworkSnippet = homework,
                badgeText = gradeBadge,
                numericGrade = numericGrade,
                isAbsent = isAbsent,
                detailUrl = detailUrl
            )
            val existing = eventsById[id]
            eventsById[id] = if (existing == null) event else mergeLessonEvents(existing, event)
        }
        return eventsById.values.sortedWith(compareBy<LessonEvent> { it.dateIso }.thenBy { it.periodNumber })
    }

    fun extractDialogUrl(rawJsUrl: String): String? {
        if (rawJsUrl.isBlank()) return null
        if (rawJsUrl.startsWith("http")) return rawJsUrl
        val match = Regex("apex\\.theme42\\.dialog\\(\\s*'([^']+)'").find(rawJsUrl)
            ?: return null
        val decoded = match.groupValues[1]
            .replace("\\u002F", "/")
            .replace("\\u0026", "&")
            .replace("\\u003D", "=")
        return when {
            decoded.startsWith("http") -> decoded
            decoded.startsWith("/") -> "https://agenda.sime.md$decoded"
            else -> "https://agenda.sime.md/ords/r/agenda/main/$decoded"
        }
    }

    fun parseLessonDetailPage(html: String): LessonDetail {
        val doc = Jsoup.parse(html)
        val period = doc.selectFirst(".lesson-hero-badge")?.text()?.trim()?.toIntOrNull()
            ?: hiddenValue(doc, "P19_LESSON_ORDER_ID").toIntOrNull() ?: 0
        val subject = doc.selectFirst(".lesson-hero-title")?.text()?.trim()
            ?: hiddenValue(doc, "P19_DISCIPLINY_NAME")
        val date = doc.selectFirst(".lesson-hero-date span")?.text()?.trim()
            ?: hiddenValue(doc, "P19_LESSON_DATE")

        val sections = doc.select(".lesson-view .card-section")
        var topic = ""
        var teacherMsg = ""
        var evaluation: String? = null
        var homework = ""
        var hwDueDate: String? = null
        var hwCreatedDate: String? = null

        sections.forEach { sec ->
            val heading = sec.selectFirst("h3")?.text()?.trim()?.lowercase().orEmpty()
            val bodyText = sec.selectFirst(".lesson-text")?.text()?.trim()
                ?: sec.select("ul").text().trim()
            when {
                heading.contains("subiect") -> topic = bodyText
                heading.contains("mesaj") -> {
                    // This card also holds "Nota / absență" on the right
                    val rawMsg = sec.selectFirst(".lesson-text")?.text()?.trim()
                        ?: sec.selectFirst("p")?.text()?.trim().orEmpty()
                    teacherMsg = if (rawMsg.equals("Nota / absență", ignoreCase = true)) "" else rawMsg
                    val gradeChip = sec.select(".nota-badge, .grade, .evaluation-badge, span")
                        .firstOrNull { el ->
                            val parts = GradeCalculator.parseEvaluationTokens(el.text())
                            parts.isNotEmpty() && parts.all {
                                it.matches(Regex("^(\\d{1,2}|a|A|Foarte bine|Bine|Suficient|Insuficient)$"))
                            }
                        }?.text()?.trim()
                    if (!gradeChip.isNullOrBlank()) evaluation = gradeChip
                }
                heading.contains("activit") -> {
                    sec.select("li").forEach { li ->
                        val t = li.text().trim()
                        if (t.startsWith("Pentru data de:", ignoreCase = true)) {
                            hwDueDate = t.substringAfter(":").trim().takeIf { it.isNotBlank() }
                        } else if (t.startsWith("Data complet", ignoreCase = true)) {
                            hwCreatedDate = t.substringAfter(":").trim().takeIf { it.isNotBlank() }
                        }
                    }
                    homework = sec.selectFirst(".lesson-text, .homework-text")?.text()?.trim()
                        ?: hiddenValue(doc, "P19_HOME_WORK_TXT")
                }
            }
        }

        if (topic.isBlank()) topic = hiddenValue(doc, "P19_LESSON_SUBJECT")
        if (homework.isBlank()) homework = hiddenValue(doc, "P19_HOME_WORK_TXT")
        if (evaluation.isNullOrBlank()) evaluation = hiddenValue(doc, "P19_EVALUATION").takeIf { it.isNotBlank() }

        val meetingLink = hiddenValue(doc, "P19_MEETING_ROOM_LINK").takeIf { it.isNotBlank() }
            ?: doc.selectFirst(".lesson-view a[href^='http']")?.attr("href")

        val isSummative = hiddenValue(doc, "P19_SUMATIVA").equals("1", ignoreCase = true) ||
            hiddenValue(doc, "P19_SUMATIVA").equals("Y", ignoreCase = true) ||
            doc.text().contains("sumativ", ignoreCase = true)
        val isTeza = hiddenValue(doc, "P19_TEZA_FLG").equals("1", ignoreCase = true) ||
            hiddenValue(doc, "P19_TEZA_FLG").equals("Y", ignoreCase = true)

        return LessonDetail(
            subject = subject,
            periodNumber = period,
            date = date,
            topic = topic,
            teacherMessage = teacherMsg,
            evaluation = evaluation,
            homework = homework,
            homeworkDueDate = hwDueDate,
            homeworkCreatedDate = hwCreatedDate,
            isSummative = isSummative,
            isTeza = isTeza,
            meetingLink = meetingLink
        )
    }

    fun extractMainPageApexContext(html: String): MainPageApexContext {
        val doc = Jsoup.parse(html)
        val pInstance = hiddenValue(doc, "p_instance").ifBlank { hiddenValue(doc, "pInstance") }
        val pContext = hiddenValue(doc, "pContext")
        val pSalt = hiddenValue(doc, "pSalt")
        val pProtected = hiddenValue(doc, "pPageItemsProtected")
        val eleveId = hiddenValue(doc, "P1_ELEVE_ID")
        val eleveChecksum = dataForChecksum(doc, "P1_ELEVE_ID")

        val sem1Ajax = Regex("""report\.init\(\s*["']sem1["']\s*,\s*["']([^"']+)["']""")
            .find(html)?.groupValues?.get(1)?.let(::unescapeApexJsString).orEmpty()
        val sem2Ajax = Regex("""report\.init\(\s*["']sem2["']\s*,\s*["']([^"']+)["']""")
            .find(html)?.groupValues?.get(1)?.let(::unescapeApexJsString).orEmpty()
        val calAjax = Regex(""""ajaxIdentifier"\s*:\s*"(UkVHSU9OIFRZUEV-fjU0Njg4NjE2[^"]+)"""")
            .find(html)?.groupValues?.get(1)?.let(::unescapeApexJsString).orEmpty()

        val studyYearStart = hiddenValue(doc, "P1_STUDY_YEAR").toIntOrNull()
            ?: LocalDate.now().let { if (it.monthValue >= 8) it.year else it.year - 1 }

        return MainPageApexContext(
            pInstance = pInstance,
            pContext = pContext,
            pSalt = pSalt,
            pProtected = pProtected,
            eleveId = eleveId,
            eleveChecksum = eleveChecksum,
            sem1Ajax = sem1Ajax,
            sem2Ajax = sem2Ajax,
            calAjax = calAjax,
            studyYearStart = studyYearStart
        )
    }

    fun extractLoginDialogUrl(publicHtml: String, apexCode: Int): String? {
        val decoded = unescapeApexJsString(Parser.unescapeEntities(publicHtml, false))
        return Regex("""(/ords/r/agenda/main/login_desktop\?p101_user_type=$apexCode[^'"]+)""")
            .find(decoded)
            ?.groupValues
            ?.get(1)
    }

    fun extractLoginDialogForm(dialogHtml: String): LoginDialogForm? {
        val doc = Jsoup.parse(dialogHtml)
        val pInstance = hiddenValue(doc, "p_instance").ifBlank { hiddenValue(doc, "pInstance") }
        val pSubmissionId = hiddenValue(doc, "p_page_submission_id")
            .ifBlank { hiddenValue(doc, "pPageSubmissionId") }
        val pContext = hiddenValue(doc, "pContext")
        val pSalt = hiddenValue(doc, "pSalt")
        val pProtected = hiddenValue(doc, "pPageItemsProtected")
        if (pInstance.isBlank() || pSubmissionId.isBlank() || pSalt.isBlank()) return null

        return LoginDialogForm(
            pInstance = pInstance,
            pSubmissionId = pSubmissionId,
            pContext = pContext,
            pSalt = pSalt,
            pProtected = pProtected,
            userTypeValue = hiddenValue(doc, "P101_USER_TYPE"),
            userTypeChecksum = dataForChecksum(doc, "P101_USER_TYPE"),
            userTypeNameValue = hiddenValue(doc, "P101_USER_TYPE_NAME"),
            userTypeNameChecksum = dataForChecksum(doc, "P101_USER_TYPE_NAME")
        )
    }

    fun parseLoginAcceptResponse(jsonText: String): LoginAcceptOutcome {
        val obj = runCatching { JSONObject(jsonText) }.getOrElse {
            return LoginAcceptOutcome.InvalidResponse("Răspuns invalid JSON")
        }

        val errObjMsg = obj.optJSONObject("error")?.optString("message").orEmpty()
        val errArrMsg = obj.optJSONArray("errors")?.optJSONObject(0)?.optString("message").orEmpty()
        val rawErr = errObjMsg.ifBlank { errArrMsg }
        if (rawErr.isNotBlank()) {
            val clean = Jsoup.parse(rawErr).text().trim().ifBlank { "Autentificare eșuată." }
            return LoginAcceptOutcome.AuthError(clean)
        }

        val redirectUrl = obj.optString("redirectURL").trim()
        val b64Match = Regex("""atob\(\s*["']([^"']+)["']\s*\)""").find(redirectUrl)
        if (b64Match != null) {
            val decoded = runCatching {
                String(Base64.getDecoder().decode(b64Match.groupValues[1]), Charsets.UTF_8)
            }.getOrNull()
            return if (!decoded.isNullOrBlank()) {
                LoginAcceptOutcome.Success(decoded)
            } else {
                LoginAcceptOutcome.InvalidResponse("Redirect Base64 invalid")
            }
        }
        if (redirectUrl.startsWith("/ords/") || redirectUrl.startsWith("http")) {
            return LoginAcceptOutcome.Success(redirectUrl)
        }
        return LoginAcceptOutcome.AuthError("Nume de utilizator sau parolă incorectă.")
    }

    fun extractUserEleveId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return Regex("[?&]user_eleve_id=([A-Za-z0-9]+)", RegexOption.IGNORE_CASE)
            .find(url)
            ?.groupValues
            ?.get(1)
    }

    private fun unescapeApexJsString(raw: String): String {
        return raw
            .replace("\\u002F", "/")
            .replace("\\u0026", "&")
            .replace("\\u003D", "=")
    }

    private fun dataForChecksum(doc: Document, itemName: String): String {
        return doc.selectFirst("input[data-for='$itemName']")?.attr("value")?.trim().orEmpty()
    }

    private fun hiddenValue(doc: Document, id: String): String {
        return doc.selectFirst("#$id, input[name='$id']")?.attr("value")?.trim().orEmpty()
    }

    private fun toTitleCase(input: String): String {
        return input.lowercase()
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercaseChar() }
            }
    }
}
