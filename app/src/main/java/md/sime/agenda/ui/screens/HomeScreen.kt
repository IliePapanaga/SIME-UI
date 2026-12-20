package md.sime.agenda.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.model.LessonEvent
import md.sime.agenda.model.PortalSnapshot
import md.sime.agenda.ui.components.AttendanceRing
import md.sime.agenda.ui.components.CircularHomeworkCheck
import md.sime.agenda.ui.components.EvaluationBadge
import md.sime.agenda.ui.components.HairlineDivider
import md.sime.agenda.ui.components.SectionHeader
import md.sime.agenda.ui.components.SimeCard
import md.sime.agenda.ui.components.SubjectAccentBar
import md.sime.agenda.ui.theme.SimeTheme
import java.time.LocalDate

private val HOME_RO_DAYS_FULL = listOf(
    "Duminică", "Luni", "Marți", "Miercuri", "Joi", "Vineri", "Sâmbătă"
)

@Composable
fun HomeScreen(
    snapshot: PortalSnapshot?,
    scheduleEvents: List<LessonEvent>,
    liveOverallAverage: Double?,
    completedHomeworkIds: Set<String>,
    onToggleHomework: (String) -> Unit,
    onJumpToScheduleDate: (dateIso: String, subject: String?) -> Unit,
    onOpenGrades: () -> Unit,
    onOpenAbsences: () -> Unit,
    onOpenLessonDetail: (LessonEvent) -> Unit,
    selectedSemester: Int = 1
) {
    val colors = SimeTheme.colors

    if (snapshot == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Se sincronizează datele de pe SIME...",
                color = colors.textSecondary,
                fontSize = 14.sp
            )
        }
        return
    }

    val today = LocalDate.now()
    val todayIso = today.toString()
    val todayLessons = scheduleEvents.filter { it.dateIso == todayIso }

    val (previewDateIso, previewTitle, previewLessons) = if (todayLessons.isNotEmpty()) {
        Triple(todayIso, "Astăzi", todayLessons)
    } else {
        val nextDay = scheduleEvents
            .firstOrNull { it.dateIso > todayIso }
            ?.dateIso
        if (nextDay != null) {
            val d = LocalDate.parse(nextDay)
            val dayName = HOME_RO_DAYS_FULL[d.dayOfWeek.value % 7]
            Triple(
                nextDay,
                "$dayName, ${GradeCalculator.formatIsoToShortDisplay(nextDay)}",
                scheduleEvents.filter { it.dateIso == nextDay }
            )
        } else {
            val latestDay = scheduleEvents.lastOrNull { it.dateIso <= todayIso }?.dateIso
            if (latestDay != null) {
                Triple(
                    latestDay,
                    "Ultima zi cu ore (${GradeCalculator.formatIsoToShortDisplay(latestDay)})",
                    scheduleEvents.filter { it.dateIso == latestDay }
                )
            } else {
                Triple(todayIso, "Orarul zilei", emptyList())
            }
        }
    }

    val totalAbsences = snapshot.cumulativeAbsences.sem1Total + snapshot.cumulativeAbsences.sem2Total
    val unmotAbs = snapshot.cumulativeAbsences.sem1Unmotivated + snapshot.cumulativeAbsences.sem2Unmotivated
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 14.dp,
            end = 16.dp,
            bottom = 96.dp + navBottom
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Bento Metrics Row (3 separate tonal cards)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoMetricTile(
                    label = "Media",
                    value = GradeCalculator.formatAverage(liveOverallAverage),
                    subtext = if (selectedSemester == 1) "Sem. I" else "Sem. II",
                    onClick = onOpenGrades,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                BentoMetricTile(
                    label = "Prezență",
                    value = "${snapshot.presencePercent}%",
                    subtext = "Semestrial",
                    onClick = onOpenAbsences,
                    trailing = {
                        AttendanceRing(
                            percent = snapshot.presencePercent,
                            size = 36.dp
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                BentoMetricTile(
                    label = "Absențe",
                    value = totalAbsences.toString(),
                    subtext = "$unmotAbs nemot.",
                    onClick = onOpenAbsences,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // 2. Lesson Replacements Notice (borderless soft amber)
        if (snapshot.hasReplacements && snapshot.replacementsText.isNotBlank()) {
            item {
                SimeCard(
                    backgroundColor = colors.badgeQualBg,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "Lecții înlocuite",
                        color = colors.badgeQualText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = snapshot.replacementsText,
                        color = colors.textPrimary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        // 3. Today / Next School Day Lessons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = previewTitle,
                    trailing = "Orar",
                    onTrailingClick = { onJumpToScheduleDate(previewDateIso, null) }
                )
                if (previewLessons.isEmpty()) {
                    SimeCard {
                        Text(
                            text = "Nicio lecție programată.",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    SimeCard(contentPadding = PaddingValues(0.dp)) {
                        previewLessons.forEachIndexed { idx, lesson ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenLessonDetail(lesson) }
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = lesson.periodNumber.toString(),
                                    color = colors.textMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(20.dp)
                                )
                                Text(
                                    text = lesson.startTime,
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.width(42.dp)
                                )
                                SubjectAccentBar(
                                    subject = lesson.subject,
                                    width = 3.dp,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = lesson.subject,
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        letterSpacing = (-0.2).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = buildList {
                                        if (!lesson.room.isNullOrBlank()) add("Cab. ${lesson.room}")
                                        if (lesson.teacher.isNotBlank()) add(lesson.teacher)
                                    }.joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(1.dp))
                                        Text(
                                            text = meta,
                                            color = colors.textMuted,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val parsedTokens = GradeCalculator.parseEvaluationTokens(lesson.badgeText)
                                val evalTokens = if (lesson.isAbsent && parsedTokens.none { GradeCalculator.isAbsentToken(it) }) {
                                    listOf("a") + parsedTokens
                                } else {
                                    parsedTokens
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                if (evalTokens.isNotEmpty()) {
                                    val isDescSub = GradeCalculator.isDescriptorOnlySubject(lesson.subject)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        evalTokens.forEach { tok ->
                                            val isAbsTok = GradeCalculator.isAbsentToken(tok)
                                            val numTok = if (!isAbsTok && !isDescSub) {
                                                tok.replace(',', '.').toDoubleOrNull()?.toInt()
                                            } else {
                                                null
                                            }
                                            val isQual = !isAbsTok && !isDescSub && numTok == null &&
                                                GradeCalculator.canonicalQualifier(tok) != null
                                            val isDesc = !isAbsTok && (isDescSub || (numTok == null && !isQual))
                                            EvaluationBadge(
                                                text = if (isAbsTok) "ABS" else tok,
                                                isAbsent = isAbsTok,
                                                numericGrade = numTok,
                                                isQualifier = isQual,
                                                isDescriptor = isDesc,
                                                small = true
                                            )
                                        }
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < previewLessons.lastIndex) {
                                HairlineDivider(insetStart = 78.dp)
                            }
                        }
                    }
                }
            }
        }

        // 4. Homework Checklist (Teme)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Teme")
                if (snapshot.homeworkItems.isEmpty()) {
                    SimeCard {
                        Text(
                            text = "Nicio temă afișată momentan.",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    SimeCard(contentPadding = PaddingValues(0.dp)) {
                        snapshot.homeworkItems.forEachIndexed { idx, hw ->
                            val isDone = hw.id in completedHomeworkIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleHomework(hw.id) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                CircularHomeworkCheck(
                                    checked = isDone,
                                    modifier = Modifier.padding(top = 1.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = hw.subject,
                                            color = if (isDone) colors.textMuted else colors.textPrimary,
                                            fontSize = 14.5.sp,
                                            letterSpacing = (-0.15).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hw.date.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = GradeCalculator.formatDisplayToShort(hw.date),
                                                color = colors.textMuted,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = hw.text,
                                        color = if (isDone) colors.textMuted else colors.textSecondary,
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                }
                            }
                            if (idx < snapshot.homeworkItems.lastIndex) {
                                HairlineDivider(insetStart = 50.dp)
                            }
                        }
                    }
                }
            }
        }

        // 5. Recent Evaluations (Note recente)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Note recente",
                    trailing = "Toate",
                    onTrailingClick = onOpenGrades
                )
                if (snapshot.recentEvaluations.isEmpty()) {
                    SimeCard {
                        Text(
                            text = "Nu există note recente.",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    SimeCard(contentPadding = PaddingValues(0.dp)) {
                        snapshot.recentEvaluations.forEachIndexed { idx, eval ->
                            val dateIso = GradeCalculator.parseDisplayDateToIso(eval.date)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = dateIso != null) {
                                        if (dateIso != null) {
                                            onJumpToScheduleDate(dateIso, eval.subject)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = GradeCalculator.formatDisplayToShort(eval.date),
                                    color = colors.textMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.width(42.dp)
                                )
                                Text(
                                    text = eval.subject,
                                    color = colors.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))

                                val tokens = GradeCalculator.parseEvaluationTokens(eval.grade)
                                val isDescSub = GradeCalculator.isDescriptorOnlySubject(eval.subject)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    tokens.forEach { tok ->
                                        val isAbsTok = GradeCalculator.isAbsentToken(tok)
                                        val numTok = if (!isAbsTok && !isDescSub) {
                                            tok.replace(',', '.').toDoubleOrNull()?.toInt()
                                        } else {
                                            null
                                        }
                                        val isQual = !isAbsTok && !isDescSub && numTok == null &&
                                            GradeCalculator.canonicalQualifier(tok) != null
                                        val isDesc = !isAbsTok && (isDescSub || (numTok == null && !isQual))
                                        EvaluationBadge(
                                            text = if (isAbsTok) "ABS" else tok,
                                            isAbsent = isAbsTok,
                                            numericGrade = numTok,
                                            isQualifier = isQual,
                                            isDescriptor = isDesc
                                        )
                                    }
                                }

                                if (dateIso != null) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < snapshot.recentEvaluations.lastIndex) {
                                HairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoMetricTile(
    label: String,
    value: String,
    subtext: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = SimeTheme.colors
    SimeCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 14.dp),
        onClick = onClick
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    color = colors.textPrimary,
                    fontSize = 25.sp,
                    letterSpacing = (-0.9).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtext,
                    color = colors.textMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(6.dp))
                trailing()
            }
        }
    }
}
