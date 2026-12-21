package md.sime.agenda

import md.sime.agenda.model.AbsenceFilterMode
import md.sime.agenda.model.AbsenceSortMode
import md.sime.agenda.model.DailyAbsence
import md.sime.agenda.model.DatedGrade
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.model.LessonEvent
import md.sime.agenda.model.StudentProfile
import md.sime.agenda.model.SubjectEvaluationType
import md.sime.agenda.model.SubjectGrades
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeCalculatorTest {

    @Test
    fun subjectAndOverallAverages_updateLiveWithMarksAndTeza() {
        val bio = SubjectGrades(
            semester = 1,
            subject = "Biologie",
            rawEntries = listOf("10", "10"),
            datedGrades = listOf(DatedGrade("1", 10, "10"), DatedGrade("2", 10, "10")),
            numericGrades = listOf(10, 10),
            qualifiers = emptyList(),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = 10.0
        )
        val math = SubjectGrades(
            semester = 1,
            subject = "Matematică",
            rawEntries = listOf("9", "10"),
            datedGrades = listOf(DatedGrade("3", 9, "9"), DatedGrade("4", 10, "10")),
            numericGrades = listOf(9, 10),
            qualifiers = emptyList(),
            teza = 8,
            tezaRaw = "8",
            officialAverage = null,
            liveAverage = null
        )

        // With teza: ((9+10)/2 + 8) / 2 = (9.5 + 8)/2 = 8.75
        val mathWithTeza = GradeCalculator.calculateSubjectAverage(math.numericGrades, math.teza)
        assertEquals(8.75, mathWithTeza!!, 0.0001)

        // Overall average without simulation: (10.0 + 8.75) / 2 = 9.375 -> truncated to 9.37
        val overallBefore = GradeCalculator.calculateOverallAverage(listOf(bio, math))
        assertEquals(9.37, overallBefore!!, 0.0001)
        assertEquals("9.37", GradeCalculator.formatAverage(overallBefore))

        // Simulate adding a 10 to Matematică: current mean (9+10+10)/3 = 9.6667, with teza 8 => 8.8333 -> 8.83
        // Overall: (10.0 + 8.83) / 2 = 9.415 -> truncated to 9.41
        val overallAfter = GradeCalculator.calculateOverallAverage(
            listOf(bio, math),
            simulatedBySubject = mapOf("Matematică" to listOf(10))
        )
        assertEquals(9.41, overallAfter!!, 0.0001)
        assertEquals("9.41", GradeCalculator.formatAverage(overallAfter))
    }

    @Test
    fun averages_truncateWithoutRoundingUp() {
        // 29 / 3 = 9.6666... -> 9.66 (not 9.67)
        val avg966 = GradeCalculator.calculateSubjectAverage(listOf(10, 10, 9), null)
        assertEquals(9.66, avg966!!, 0.0001)
        assertEquals("9.66", GradeCalculator.formatAverage(avg966))
        assertEquals("9.66", GradeCalculator.formatAverage(9.669))

        // Exact floating-point edge case (8.29 * 100 = 828.9999999999999 in IEEE-754)
        assertEquals(8.29, GradeCalculator.truncateTo2(8.29), 0.0001)
        assertEquals("8.29", GradeCalculator.formatAverage(8.29))

        // Whole semester overall average also truncates: (10.00 + 10.00 + 9.00) / 3 = 9.666... -> 9.66
        val mkSubj = { name: String, marks: List<Int> ->
            SubjectGrades(
                semester = 1,
                subject = name,
                rawEntries = marks.map { it.toString() },
                datedGrades = marks.mapIndexed { idx, v -> DatedGrade("${name}_$idx", v, v.toString()) },
                numericGrades = marks,
                qualifiers = emptyList(),
                teza = null,
                tezaRaw = null,
                officialAverage = null,
                liveAverage = null
            )
        }
        val semOverall = GradeCalculator.calculateOverallAverage(
            listOf(
                mkSubj("S1", listOf(10)),
                mkSubj("S2", listOf(10)),
                mkSubj("S3", listOf(9))
            )
        )
        assertEquals(9.66, semOverall!!, 0.0001)
        assertEquals("9.66", GradeCalculator.formatAverage(semOverall))
    }

    @Test
    fun enrichGradesWithDates_matchesScheduleEventsToReusitaMarks() {
        val chimie = SubjectGrades(
            semester = 1,
            subject = "Chimie",
            rawEntries = listOf("10", "9", "10", "10"),
            datedGrades = listOf(
                DatedGrade("c0", 10, "10"),
                DatedGrade("c1", 9, "9"),
                DatedGrade("c2", 10, "10"),
                DatedGrade("c3", 10, "10")
            ),
            numericGrades = listOf(10, 9, 10, 10),
            qualifiers = emptyList(),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = 9.75
        )
        val events = listOf(
            LessonEvent(
                id = "e1", dateIso = "2026-11-04", dateDisplay = "04.11.2026",
                periodNumber = 2, startTime = "09:25", endTime = "10:10",
                subject = "Chimie", room = "105", teacher = "Prunici Ludmila",
                homeworkSnippet = null, badgeText = "10", numericGrade = 10,
                isAbsent = false, detailUrl = "url1"
            ),
            LessonEvent(
                id = "e2", dateIso = "2026-11-09", dateDisplay = "09.11.2026",
                periodNumber = 3, startTime = "10:20", endTime = "11:05",
                subject = "Chimie", room = "105", teacher = "Prunici Ludmila",
                homeworkSnippet = null, badgeText = "10", numericGrade = 10,
                isAbsent = false, detailUrl = "url2"
            )
        )

        val enriched = GradeCalculator.enrichGradesWithDates(listOf(chimie), emptyList(), events).first()
        assertNull(enriched.datedGrades[0].dateIso)
        assertNull(enriched.datedGrades[1].dateIso)
        assertEquals("2026-11-04", enriched.datedGrades[2].dateIso)
        assertEquals("2026-11-09", enriched.datedGrades[3].dateIso)
        assertEquals("url2", enriched.datedGrades[3].detailUrl)
    }

    @Test
    fun groupAndSortAbsencesByDay_sortsAndFiltersProperly() {
        val absences = listOf(
            DailyAbsence("05.10.2026", GradeCalculator.parseDisplayDateToEpochDay("05.10.2026"), "2", "Fizica", true, 54, "Octombrie 2026"),
            DailyAbsence("16.10.2026", GradeCalculator.parseDisplayDateToEpochDay("16.10.2026"), "1", "Engleză", true, 56, "Octombrie 2026"),
            DailyAbsence("16.10.2026", GradeCalculator.parseDisplayDateToEpochDay("16.10.2026"), "2", "Geografie", true, 57, "Octombrie 2026"),
            DailyAbsence("06.11.2026", GradeCalculator.parseDisplayDateToEpochDay("06.11.2026"), "1", "Engleză", false, 61, "Noiembrie 2026")
        )

        val newest = GradeCalculator.groupAndSortAbsencesByDay(absences, AbsenceSortMode.NEWEST, AbsenceFilterMode.ALL)
        assertEquals(listOf("06.11.2026", "16.10.2026", "05.10.2026"), newest.map { it.dateDisplay })

        val oldest = GradeCalculator.groupAndSortAbsencesByDay(absences, AbsenceSortMode.OLDEST, AbsenceFilterMode.ALL)
        assertEquals(listOf("05.10.2026", "16.10.2026", "06.11.2026"), oldest.map { it.dateDisplay })

        val mostPerDay = GradeCalculator.groupAndSortAbsencesByDay(absences, AbsenceSortMode.MOST_PER_DAY, AbsenceFilterMode.ALL)
        assertEquals("16.10.2026", mostPerDay.first().dateDisplay)
        assertEquals(2, mostPerDay.first().items.size)

        val unmotivatedOnly = GradeCalculator.groupAndSortAbsencesByDay(absences, AbsenceSortMode.NEWEST, AbsenceFilterMode.UNMOTIVATED)
        assertEquals(1, unmotivatedOnly.size)
        assertEquals("06.11.2026", unmotivatedOnly.first().dateDisplay)
    }

    @Test
    fun parseRomanianDateToIso_parsesFullRomanianMonthNames() {
        assertEquals("2026-10-06", GradeCalculator.parseRomanianDateToIso("6 octombrie 2026"))
        assertEquals("2026-09-28", GradeCalculator.parseRomanianDateToIso("28 septembrie 2026"))
        assertEquals("2026-11-17", GradeCalculator.parseRomanianDateToIso("17.11.2026"))
    }

    @Test
    fun qualifierSubjects_simulateAndComputeSummaryQualifiers() {
        val pe = SubjectGrades(
            semester = 1,
            subject = "Educație fizică",
            rawEntries = listOf("Foarte bine"),
            datedGrades = listOf(DatedGrade("q1", null, "Foarte bine")),
            numericGrades = emptyList(),
            qualifiers = listOf("Foarte bine"),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = null
        )

        assertTrue(GradeCalculator.isQualifierSubject(pe))
        assertEquals("Foarte bine", GradeCalculator.calculateQualifierSummary(pe.qualifiers))

        val simulated = GradeCalculator.applySimulatedMarks(
            subject = pe,
            simulatedMarks = emptyList(),
            simulatedQualifiers = listOf("Bine", "Bine")
        )
        assertEquals(listOf("Foarte bine", "Bine", "Bine"), simulated.qualifiers)
        assertEquals(3, simulated.datedGrades.size)
        assertTrue(simulated.datedGrades.last().isSimulated)
        assertEquals("Bine", GradeCalculator.calculateQualifierSummary(simulated.qualifiers))

        val math = SubjectGrades(
            semester = 1,
            subject = "Matematică",
            rawEntries = listOf("10"),
            datedGrades = listOf(DatedGrade("m1", 10, "10")),
            numericGrades = listOf(10),
            qualifiers = emptyList(),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = 10.0
        )
        assertFalse(GradeCalculator.isQualifierSubject(math))
        assertEquals(SubjectEvaluationType.NUMERIC, GradeCalculator.getEvaluationType(math))

        val edSoc = SubjectGrades(
            semester = 1,
            subject = "Educație pentru societate",
            rawEntries = emptyList(),
            datedGrades = emptyList(),
            numericGrades = emptyList(),
            qualifiers = emptyList(),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = null
        )
        val dezv = edSoc.copy(subject = "Dezvoltare personală")
        val litUniv = edSoc.copy(subject = "Literatura universală")

        assertEquals(SubjectEvaluationType.QUALIFIER, GradeCalculator.getEvaluationType(pe))
        assertEquals(SubjectEvaluationType.DESCRIPTOR_ONLY, GradeCalculator.getEvaluationType(edSoc))
        assertEquals(SubjectEvaluationType.DESCRIPTOR_ONLY, GradeCalculator.getEvaluationType(dezv))
        assertEquals(SubjectEvaluationType.NUMERIC, GradeCalculator.getEvaluationType(litUniv))

        // Even if SIME stores numeric descriptor values (e.g. 4, 7) on Educație pentru societate,
        // it must remain DESCRIPTOR_ONLY, have liveAverage == null, and never affect overall GPA.
        val edSocWithNums = edSoc.copy(
            rawEntries = listOf("4", "7"),
            datedGrades = listOf(DatedGrade("d1", 4, "4"), DatedGrade("d2", 7, "7")),
            numericGrades = listOf(4, 7),
            liveAverage = 5.5
        )
        assertEquals(SubjectEvaluationType.DESCRIPTOR_ONLY, GradeCalculator.getEvaluationType(edSocWithNums))
        assertNull(GradeCalculator.applySimulatedMarks(edSocWithNums, emptyList()).liveAverage)
        assertEquals(10.0, GradeCalculator.calculateOverallAverage(listOf(math, edSocWithNums))!!, 0.0001)
    }

    @Test
    fun enrichGradesWithDates_matchesGradeFromCompositeAbsenceEvent() {
        val biologie = SubjectGrades(
            semester = 1,
            subject = "Biologie",
            rawEntries = listOf("10"),
            datedGrades = listOf(DatedGrade("b0", 10, "10")),
            numericGrades = listOf(10),
            qualifiers = emptyList(),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = 10.0
        )
        val events = listOf(
            LessonEvent(
                id = "2026-11-06_5_Biologie",
                dateIso = "2026-11-06",
                dateDisplay = "06.11.2026",
                periodNumber = 5,
                startTime = "12:30",
                endTime = "13:15",
                subject = "Biologie",
                room = null,
                teacher = "Prof. X",
                homeworkSnippet = null,
                badgeText = "a/10",
                numericGrade = 10,
                isAbsent = true,
                detailUrl = "url_bio"
            )
        )

        val enriched = GradeCalculator.enrichGradesWithDates(listOf(biologie), emptyList(), events).first()
        assertEquals("2026-11-06", enriched.datedGrades[0].dateIso)
        assertEquals("06.11.2026", enriched.datedGrades[0].dateDisplay)
        assertEquals("url_bio", enriched.datedGrades[0].detailUrl)
    }

    @Test
    fun simulatedTeza_calculatesWithoutAndWithExistingTeza() {
        val romana = SubjectGrades(
            semester = 1,
            subject = "Limba și literatura română",
            rawEntries = listOf("9", "10", "10"),
            datedGrades = listOf(
                DatedGrade("r1", 9, "9"),
                DatedGrade("r2", 10, "10"),
                DatedGrade("r3", 10, "10")
            ),
            numericGrades = listOf(9, 10, 10),
            qualifiers = emptyList(),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = 9.66
        )
        val math = SubjectGrades(
            semester = 1,
            subject = "Matematică",
            rawEntries = listOf("9", "10"),
            datedGrades = listOf(DatedGrade("m1", 9, "9"), DatedGrade("m2", 10, "10")),
            numericGrades = listOf(9, 10),
            qualifiers = emptyList(),
            teza = 8,
            tezaRaw = "8",
            officialAverage = null,
            liveAverage = 8.75
        )
        val edSoc = SubjectGrades(
            semester = 1,
            subject = "Educație pentru societate",
            rawEntries = emptyList(),
            datedGrades = emptyList(),
            numericGrades = emptyList(),
            qualifiers = emptyList(),
            teza = null,
            tezaRaw = null,
            officialAverage = null,
            liveAverage = null
        )

        // Subject without teza: mean(9,10,10)=9.6666..., with simTeza=8 => (9.6666... + 8)/2 = 8.8333... -> 8.83
        val romanaSim = GradeCalculator.applySimulatedMarks(romana, emptyList(), simulatedTeza = 8)
        assertNull(romanaSim.teza) // real teza preserved
        assertEquals(8.83, romanaSim.liveAverage!!, 0.0001)

        // Subject with existing teza=8 overridden by simTeza=10: (9.5 + 10)/2 = 9.75
        val mathSim = GradeCalculator.applySimulatedMarks(math, emptyList(), simulatedTeza = 10)
        assertEquals(8, mathSim.teza) // real teza preserved
        assertEquals("8", mathSim.tezaRaw)
        assertEquals(9.75, mathSim.liveAverage!!, 0.0001)

        // Combined simulated mark + simulated teza on romana: mean(9,10,10,10)=9.75, simTeza=9 => 9.375 -> 9.37
        val romanaBoth = GradeCalculator.applySimulatedMarks(romana, listOf(10), simulatedTeza = 9)
        assertEquals(9.37, romanaBoth.liveAverage!!, 0.0001)

        // Overall average with simulated teze (descriptor-only ignores simulated teza)
        // romana: 8.83, math: 9.75 => (8.83 + 9.75) / 2 = 9.29
        val overall = GradeCalculator.calculateOverallAverage(
            subjects = listOf(romana, math, edSoc),
            simulatedBySubject = emptyMap(),
            simulatedTezaBySubject = mapOf(
                "Limba și literatura română" to 8,
                "Matematică" to 10,
                "Educație pentru societate" to 10
            )
        )
        assertEquals(9.29, overall!!, 0.0001)

        // Numeric subject with no grades yet: liveAverage equals simulated teza
        val emptyMath = math.copy(
            rawEntries = emptyList(),
            datedGrades = emptyList(),
            numericGrades = emptyList(),
            teza = null,
            tezaRaw = null,
            liveAverage = null
        )
        assertEquals(9.0, GradeCalculator.applySimulatedMarks(emptyMath, emptyList(), simulatedTeza = 9).liveAverage!!, 0.0001)
    }

    @Test
    fun supportsTezaSimulation_onlyForLiceuColegiuOrExistingTeza() {
        val liceuSchool = "Instituția Publică Liceul Teoretic „Spiru Haret”"
        val gimnaziuSchool = "Instituția Publică Gimnaziul nr. 5"
        val colegiuSchool = "Instituția Publică Colegiul Politehnic din Chișinău"
        val ceitiSchool = "Instituția Publică Centrul de Excelență în Informatică și Tehnologii Informaționale"

        // Liceu (grades 10-12 / X-XII) -> true
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "10A", schoolName = liceuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "11C", schoolName = liceuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "12 Real", schoolName = liceuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "Clasa a XI-a B", schoolName = liceuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "X-a", schoolName = liceuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "XII", schoolName = liceuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "11А", schoolName = liceuSchool)))

        // Gimnaziu and primar (grades 1-9 / I-IX) -> false (even inside a Liceul Teoretic)
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "9A", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "8B", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "7C", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "5A", schoolName = gimnaziuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "4B", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "1A", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "IX-B", schoolName = gimnaziuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "a VII-a A", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "7Б", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "", schoolName = gimnaziuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "", schoolName = liceuSchool)))
        assertFalse(GradeCalculator.supportsTezaSimulation(null))

        // Colegiu / Centru de Excelență -> true (including year 1-4 codes like 1A or group codes like P-231)
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "P-231", schoolName = colegiuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "1A", schoolName = colegiuSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "IS-21", schoolName = ceitiSchool)))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "P-231", schoolName = "IP CEITI")))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "P231", schoolName = "")))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "211", schoolName = "")))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "gr. 24", schoolName = "")))
        assertTrue(GradeCalculator.supportsTezaSimulation(StudentProfile(className = "Anul II", schoolName = "")))

        // Ground-truth override: existing real teza enables simulation regardless of class string
        val realTezaSub = SubjectGrades(
            semester = 1,
            subject = "Matematică",
            rawEntries = listOf("9"),
            datedGrades = listOf(DatedGrade("m1", 9, "9")),
            numericGrades = listOf(9),
            qualifiers = emptyList(),
            teza = 8,
            tezaRaw = "8",
            officialAverage = null,
            liveAverage = 8.5
        )
        assertTrue(
            GradeCalculator.supportsTezaSimulation(
                StudentProfile(className = "9A", schoolName = gimnaziuSchool),
                listOf(realTezaSub)
            )
        )
        // Descriptor-only subject with stray teza text should not trigger override
        val descSub = realTezaSub.copy(subject = "Educație pentru societate", teza = null, tezaRaw = "A")
        assertFalse(
            GradeCalculator.supportsTezaSimulation(
                StudentProfile(className = "7A", schoolName = gimnaziuSchool),
                listOf(descSub)
            )
        )
    }
}
