package md.sime.agenda.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.model.LessonEvent
import md.sime.agenda.ui.LessonDetailSheetState
import md.sime.agenda.ui.components.EvaluationBadge
import md.sime.agenda.ui.components.GlassIconButton
import md.sime.agenda.ui.components.GlassPillButton
import md.sime.agenda.ui.components.HairlineDivider
import md.sime.agenda.ui.components.SimeCard
import md.sime.agenda.ui.components.SubjectAccentBar
import md.sime.agenda.ui.theme.SimeTheme
import java.time.DayOfWeek
import java.time.LocalDate

private val SCHED_RO_DAYS_FULL = listOf(
    "Duminică", "Luni", "Marți", "Miercuri", "Joi", "Vineri", "Sâmbătă"
)

@Composable
fun ScheduleScreen(
    scheduleEvents: List<LessonEvent>,
    selectedDateIso: String,
    highlightedSubject: String?,
    onSelectDate: (String) -> Unit,
    onOpenLessonDetail: (LessonEvent) -> Unit
) {
    val colors = SimeTheme.colors
    val today = LocalDate.now()
    val todayIso = today.toString()
    val todayMonday = today.with(DayOfWeek.MONDAY)
    val selectedDate = runCatching { LocalDate.parse(selectedDateIso) }.getOrElse { today }
    val monday = selectedDate.with(DayOfWeek.MONDAY)
    val saturday = monday.plusDays(5)
    val hasSaturdayLessons = scheduleEvents.any { it.dateIso == saturday.toString() }
    val weekDays = (0 until if (hasSaturdayLessons) 6 else 5).map { monday.plusDays(it.toLong()) }

    val weekRangeText = buildString {
        val end = if (hasSaturdayLessons) saturday else monday.plusDays(4)
        append(GradeCalculator.formatIsoToShortDisplay(monday.toString()))
        append(" – ")
        append(GradeCalculator.formatIsoToShortDisplay(end.toString()))
    }
    val weekStartIso = weekDays.first().toString()
    val weekEndIso = weekDays.last().toString()
    val weekHasAnyLessons = scheduleEvents.any { it.dateIso in weekStartIso..weekEndIso }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Week switcher header (simplified: <  range + optional Azi  >)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                onClick = { onSelectDate(selectedDate.minusWeeks(1).toString()) },
                contentDescription = "Săptămâna anterioară"
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Săptămâna anterioară",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = weekRangeText,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    letterSpacing = (-0.3).sp,
                    fontWeight = FontWeight.Bold
                )
                if (monday != todayMonday) {
                    GlassPillButton(
                        text = "Azi",
                        onClick = { onSelectDate(todayIso) }
                    )
                }
            }

            GlassIconButton(
                onClick = { onSelectDate(selectedDate.plusWeeks(1).toString()) },
                contentDescription = "Săptămâna următoare"
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Săptămâna următoare",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Continuous Full-Week Feed centered on active/current day
        if (!weekHasAnyLessons) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 24.dp, end = 24.dp, bottom = 96.dp + navBottom),
                contentAlignment = Alignment.Center
            ) {
                SimeCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp)) {
                    Text(
                        text = "Nu există lecții înregistrate pentru săptămâna $weekRangeText.",
                        color = colors.textSecondary,
                        fontSize = 14.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            val initialIdx = weekDays.indexOfFirst { it.toString() == selectedDateIso }
                .let { if (it >= 0) it else weekDays.lastIndex }
                .coerceAtLeast(0)
            val listState = rememberLazyListState(
                initialFirstVisibleItemIndex = initialIdx,
                initialFirstVisibleItemScrollOffset = if (initialIdx > 0) -140 else 0
            )

            LaunchedEffect(selectedDateIso, highlightedSubject, weekHasAnyLessons) {
                val targetIdx = weekDays.indexOfFirst { it.toString() == selectedDateIso }
                    .let { if (it >= 0) it else weekDays.lastIndex }
                if (targetIdx >= 0 && weekHasAnyLessons) {
                    listState.scrollToItem(targetIdx, scrollOffset = -90)
                    val viewportHeight = listState.layoutInfo.viewportSize.height
                    val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
                    if (viewportHeight > 0 && itemInfo != null) {
                        val centerOffset = if (itemInfo.size < viewportHeight) {
                            -((viewportHeight - itemInfo.size) / 2)
                        } else {
                            -12
                        }
                        listState.animateScrollToItem(targetIdx, centerOffset)
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 6.dp,
                    end = 16.dp,
                    bottom = 96.dp + navBottom
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(weekDays, key = { _, day -> day.toString() }) { _, day ->
                    val dayIso = day.toString()
                    val isSelectedDay = dayIso == selectedDateIso
                    val isToday = dayIso == todayIso
                    val lessonsForDay = scheduleEvents.filter { it.dateIso == dayIso }

                    WeekDayScheduleCard(
                        day = day,
                        dayIso = dayIso,
                        isSelectedDay = isSelectedDay,
                        isToday = isToday,
                        lessons = lessonsForDay,
                        highlightedSubject = if (isSelectedDay) highlightedSubject else null,
                        onLessonClick = onOpenLessonDetail
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekDayScheduleCard(
    day: LocalDate,
    dayIso: String,
    isSelectedDay: Boolean,
    isToday: Boolean,
    lessons: List<LessonEvent>,
    highlightedSubject: String?,
    onLessonClick: (LessonEvent) -> Unit
) {
    val colors = SimeTheme.colors
    val dayName = SCHED_RO_DAYS_FULL[day.dayOfWeek.value % 7]
    val dateShort = GradeCalculator.formatIsoToShortDisplay(dayIso)
    val countLabel = if (lessons.size == 1) "1 oră" else "${lessons.size} ore"
    val highlightCard = isToday || (isSelectedDay && !highlightedSubject.isNullOrBlank())

    SimeCard(
        isHighlighted = highlightCard,
        contentPadding = PaddingValues(0.dp)
    ) {
        // Day Header (non-clickable)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "$dayName, $dateShort",
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    letterSpacing = (-0.2).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isToday) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.badgeAbsBg, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Azi",
                            color = colors.badgeAbsText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = countLabel,
                color = colors.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        HairlineDivider(insetStart = 16.dp, insetEnd = 16.dp)

        if (lessons.isEmpty()) {
            Text(
                text = "Nicio lecție înregistrată",
                color = colors.textMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
        } else {
            lessons.forEachIndexed { idx, lesson ->
                val isLessonHighlighted = !highlightedSubject.isNullOrBlank() &&
                    GradeCalculator.normalizeSubject(lesson.subject) ==
                    GradeCalculator.normalizeSubject(highlightedSubject)

                WeekDayLessonRow(
                    lesson = lesson,
                    isHighlighted = isLessonHighlighted,
                    onClick = { onLessonClick(lesson) }
                )
                if (idx < lessons.lastIndex) {
                    HairlineDivider(insetStart = 78.dp)
                }
            }
        }
    }
}

@Composable
private fun WeekDayLessonRow(
    lesson: LessonEvent,
    isHighlighted: Boolean,
    onClick: () -> Unit
) {
    val colors = SimeTheme.colors
    val rowBg = if (isHighlighted) colors.accentSoft else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .height(IntrinsicSize.Min)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Right-aligned start & end time column
        Column(
            modifier = Modifier.width(44.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = lesson.startTime,
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = lesson.endTime,
                color = colors.textMuted,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))
        SubjectAccentBar(
            subject = lesson.subject,
            width = 3.dp,
            modifier = Modifier.padding(vertical = 2.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))

        // Subject, teacher/room & homework snippet
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = lesson.subject,
                color = colors.textPrimary,
                fontSize = 14.sp,
                letterSpacing = (-0.15).sp,
                fontWeight = FontWeight.SemiBold
            )

            val meta = buildList {
                if (lesson.teacher.isNotBlank()) add(lesson.teacher)
                if (!lesson.room.isNullOrBlank()) add("Cab. ${lesson.room}")
            }.joinToString(" · ")

            if (meta.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!lesson.homeworkSnippet.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Temă: ${lesson.homeworkSnippet}",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Right evaluation / absence badge
        val parsedTokens = GradeCalculator.parseEvaluationTokens(lesson.badgeText)
        val evalTokens = if (lesson.isAbsent && parsedTokens.none { GradeCalculator.isAbsentToken(it) }) {
            listOf("a") + parsedTokens
        } else {
            parsedTokens
        }
        if (evalTokens.isNotEmpty()) {
            Spacer(modifier = Modifier.width(10.dp))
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LessonDetailSheet(
    state: LessonDetailSheetState,
    onDismiss: () -> Unit
) {
    val colors = SimeTheme.colors
    val context = LocalContext.current
    val l = state.lesson

    val dateLabel = runCatching {
        val d = LocalDate.parse(l.dateIso)
        "${SCHED_RO_DAYS_FULL[d.dayOfWeek.value % 7]}, ${GradeCalculator.formatIsoToShortDisplay(l.dateIso)}"
    }.getOrElse { l.dateDisplay }

    val metaPills = buildList {
        if (l.periodNumber > 0) {
            if (l.startTime.isNotBlank() || l.endTime.isNotBlank()) {
                add("Ora ${l.periodNumber} · ${l.startTime}–${l.endTime}")
            } else {
                add("Ora ${l.periodNumber}")
            }
        }
        if (!l.room.isNullOrBlank()) add("Cab. ${l.room}")
        if (l.teacher.isNotBlank()) add(l.teacher)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        scrimColor = colors.backdrop,
        containerColor = colors.glassBgStrong,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with 4.dp vertical subject accent bar & 34.dp GlassIconButton close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(IntrinsicSize.Min)
                        .padding(end = 12.dp)
                ) {
                    SubjectAccentBar(
                        subject = l.subject,
                        width = 4.dp,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = l.subject,
                            color = colors.textPrimary,
                            fontSize = 21.sp,
                            letterSpacing = (-0.4).sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (dateLabel.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dateLabel,
                                color = colors.textSecondary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                GlassIconButton(
                    onClick = onDismiss,
                    size = 34.dp,
                    contentDescription = "Închide"
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Închide",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Compact Metadata Strip
            if (metaPills.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    metaPills.forEach { pill ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.surfaceSecondary
                        ) {
                            Text(
                                text = pill,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            when {
                state.isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 1.8.dp,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Se încarcă detaliile...",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
                state.error != null -> {
                    Text(
                        text = state.error,
                        color = colors.badgeLowText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                state.detail != null -> {
                    val detail = state.detail
                    val evalTokens = GradeCalculator.parseEvaluationTokens(detail.evaluation)
                    if (detail.isSummative || detail.isTeza || evalTokens.isNotEmpty()) {
                        val isDescSub = GradeCalculator.isDescriptorOnlySubject(l.subject)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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
                                    text = if (isAbsTok) "ABS" else "Evaluare: $tok",
                                    isAbsent = isAbsTok,
                                    numericGrade = numTok,
                                    isQualifier = isQual,
                                    isDescriptor = isDesc
                                )
                            }
                            if (detail.isSummative) {
                                EvaluationBadge(
                                    text = "Sumativă",
                                    isQualifier = true,
                                    small = true
                                )
                            }
                            if (detail.isTeza) {
                                EvaluationBadge(
                                    text = "Teză",
                                    isDescriptor = true,
                                    small = true
                                )
                            }
                        }
                    }

                    // Single Grouped Elevated Card
                    val groupShape = RoundedCornerShape(18.dp)
                    val topicText = detail.topic.trim()
                    val homeworkText = detail.homework.trim()
                    val msgText = detail.teacherMessage.trim()
                    val dueShort = detail.homeworkDueDate
                        ?.takeIf { it.isNotBlank() }
                        ?.let { GradeCalculator.formatDisplayToShort(it) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(groupShape)
                            .background(colors.surfaceSecondary, groupShape)
                            .border(BorderStroke(0.5.dp, colors.hairline), groupShape)
                    ) {
                        LessonDetailGroupRow(
                            icon = Icons.AutoMirrored.Outlined.MenuBook,
                            label = "Subiectul lecției",
                            body = topicText.ifBlank { "Necompletat de profesor." },
                            isEmpty = topicText.isBlank()
                        )

                        HairlineDivider(insetStart = 56.dp)

                        LessonDetailGroupRow(
                            icon = Icons.AutoMirrored.Outlined.Assignment,
                            label = "Temă pentru acasă",
                            body = homeworkText.ifBlank { "Fără temă pentru acasă." },
                            isEmpty = homeworkText.isBlank(),
                            dueBadgeText = dueShort?.let { "Pentru $it" }
                        )

                        if (msgText.isNotBlank()) {
                            HairlineDivider(insetStart = 56.dp)
                            LessonDetailGroupRow(
                                icon = Icons.Outlined.ChatBubbleOutline,
                                label = "Mesajul profesorului",
                                body = msgText,
                                isEmpty = false
                            )
                        }
                    }

                    if (!detail.meetingLink.isNullOrBlank()) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(detail.meetingLink))
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.accentFg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Text(
                                text = "Deschide lecția online",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonDetailGroupRow(
    icon: ImageVector,
    label: String,
    body: String,
    isEmpty: Boolean,
    dueBadgeText: String? = null
) {
    val colors = SimeTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.surface, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!dueBadgeText.isNullOrBlank()) {
                    val pillShape = RoundedCornerShape(999.dp)
                    Box(
                        modifier = Modifier
                            .clip(pillShape)
                            .background(colors.surface, pillShape)
                            .border(BorderStroke(0.5.dp, colors.hairline), pillShape)
                            .padding(horizontal = 9.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = dueBadgeText,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body,
                color = if (isEmpty) colors.textMuted else colors.textPrimary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontStyle = if (isEmpty) FontStyle.Italic else FontStyle.Normal
            )
        }
    }
}
