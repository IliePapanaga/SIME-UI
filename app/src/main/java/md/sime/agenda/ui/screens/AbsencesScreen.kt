package md.sime.agenda.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.AbsenceFilterMode
import md.sime.agenda.model.AbsenceSortMode
import md.sime.agenda.model.DailyAbsence
import md.sime.agenda.model.DayAbsenceGroup
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.model.PortalSnapshot
import md.sime.agenda.model.SubjectAbsenceSummary
import md.sime.agenda.ui.components.AttendanceRing
import md.sime.agenda.ui.components.EvaluationBadge
import md.sime.agenda.ui.components.GlassPillButton
import md.sime.agenda.ui.components.HairlineDivider
import md.sime.agenda.ui.components.SegmentedGlassToggle
import md.sime.agenda.ui.components.SimeCard
import md.sime.agenda.ui.components.StatusDot
import md.sime.agenda.ui.theme.SimeTheme
import java.time.LocalDate
import java.time.format.TextStyle as JavaTimeTextStyle
import java.util.Locale

@Composable
fun AbsencesScreen(
    snapshot: PortalSnapshot?,
    sortMode: AbsenceSortMode,
    filterMode: AbsenceFilterMode,
    onSelectSortMode: (AbsenceSortMode) -> Unit,
    onSelectFilterMode: (AbsenceFilterMode) -> Unit,
    onJumpToScheduleDate: (dateIso: String, subject: String?) -> Unit
) {
    val colors = SimeTheme.colors
    var viewBySubject by remember { mutableStateOf(false) }

    if (snapshot == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
            contentAlignment = Alignment.Center
        ) {
            Text("Se încarcă absențele...", color = colors.textSecondary, fontSize = 14.sp)
        }
        return
    }

    val cum = snapshot.cumulativeAbsences
    val total = cum.sem1Total + cum.sem2Total
    val motivated = cum.sem1Motivated + cum.sem2Motivated
    val unmotivated = cum.sem1Unmotivated + cum.sem2Unmotivated

    val dayGroups = remember(snapshot.dailyAbsences, sortMode, filterMode) {
        GradeCalculator.groupAndSortAbsencesByDay(snapshot.dailyAbsences, sortMode, filterMode)
    }

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 96.dp + navBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Hero Summary + Filter Card
        item {
            SimeCard(
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AttendanceRing(
                            percent = snapshot.presencePercent,
                            size = 58.dp
                        )
                        Column {
                            Text(
                                text = "Prezență semestrială",
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${snapshot.presencePercent}%",
                                style = TextStyle(
                                    color = colors.textPrimary,
                                    fontSize = 32.sp,
                                    lineHeight = 35.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-1.0).sp,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$total absențe",
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "$unmotivated nemot. · $motivated mot.",
                            color = colors.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 3-segment visual progress bar: Present / Motivated / Unmotivated
                val presentFrac = (snapshot.presencePercent / 100f).coerceIn(0f, 1f)
                val absentFrac = (1f - presentFrac).coerceAtLeast(0f)
                val motFrac = if (total > 0) absentFrac * (motivated.toFloat() / total.toFloat()) else 0f
                val unmotFrac = if (total > 0) absentFrac * (unmotivated.toFloat() / total.toFloat()) else 0f

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(colors.surfaceSecondary),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (presentFrac > 0.001f) {
                        Box(
                            modifier = Modifier
                                .weight(presentFrac)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(99.dp))
                                .background(colors.green)
                        )
                    }
                    if (motFrac > 0.001f) {
                        Box(
                            modifier = Modifier
                                .weight(motFrac)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(99.dp))
                                .background(colors.textMuted.copy(alpha = 0.65f))
                        )
                    }
                    if (unmotFrac > 0.001f) {
                        Box(
                            modifier = Modifier
                                .weight(unmotFrac)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(99.dp))
                                .background(colors.red)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Borderless filter chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AbsenceFilterChip(
                        label = "Toate · $total",
                        selected = filterMode == AbsenceFilterMode.ALL,
                        isUnmotivatedChip = false,
                        onClick = { onSelectFilterMode(AbsenceFilterMode.ALL) },
                        modifier = Modifier.weight(1f)
                    )
                    AbsenceFilterChip(
                        label = "Nemot. · $unmotivated",
                        selected = filterMode == AbsenceFilterMode.UNMOTIVATED,
                        isUnmotivatedChip = true,
                        onClick = { onSelectFilterMode(AbsenceFilterMode.UNMOTIVATED) },
                        modifier = Modifier.weight(1f)
                    )
                    AbsenceFilterChip(
                        label = "Motivate · $motivated",
                        selected = filterMode == AbsenceFilterMode.MOTIVATED,
                        isUnmotivatedChip = false,
                        onClick = { onSelectFilterMode(AbsenceFilterMode.MOTIVATED) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Control Row: Pe zile / Pe discipline + GlassPillButton sort pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SegmentedGlassToggle(
                    options = listOf("Pe zile", "Pe discipline"),
                    selectedIndex = if (viewBySubject) 1 else 0,
                    onSelect = { viewBySubject = it == 1 },
                    modifier = Modifier.weight(1f)
                )

                if (!viewBySubject) {
                    val sortShortLabel = when (sortMode) {
                        AbsenceSortMode.NEWEST -> "Noi"
                        AbsenceSortMode.OLDEST -> "Vechi"
                        AbsenceSortMode.MOST_PER_DAY -> "Multe/zi"
                    }
                    GlassPillButton(
                        text = sortShortLabel,
                        onClick = {
                            val nextIdx = (sortMode.ordinal + 1) % AbsenceSortMode.entries.size
                            onSelectSortMode(AbsenceSortMode.entries[nextIdx])
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }

        if (!viewBySubject) {
            if (dayGroups.isEmpty()) {
                item {
                    SimeCard {
                        Text(
                            text = "Nu există absențe pentru filtrul selectat.",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                items(dayGroups, key = { it.dateDisplay }) { group ->
                    DayAbsenceCard(
                        group = group,
                        onJumpToDate = onJumpToScheduleDate
                    )
                }
            }
        } else {
            val filteredSubjects = snapshot.subjectAbsences
                .filter { item ->
                    val mot = item.sem1Motivated + item.sem2Motivated
                    val unmot = item.sem1Unmotivated + item.sem2Unmotivated
                    val tot = item.sem1Total + item.sem2Total
                    when (filterMode) {
                        AbsenceFilterMode.ALL -> tot > 0
                        AbsenceFilterMode.UNMOTIVATED -> unmot > 0
                        AbsenceFilterMode.MOTIVATED -> mot > 0
                    }
                }
                .sortedByDescending { item ->
                    when (filterMode) {
                        AbsenceFilterMode.ALL -> item.sem1Total + item.sem2Total
                        AbsenceFilterMode.UNMOTIVATED -> item.sem1Unmotivated + item.sem2Unmotivated
                        AbsenceFilterMode.MOTIVATED -> item.sem1Motivated + item.sem2Motivated
                    }
                }

            if (filteredSubjects.isEmpty()) {
                item {
                    SimeCard {
                        Text(
                            text = "Nu există absențe pe discipline pentru filtrul selectat.",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                items(filteredSubjects, key = { it.subject }) { item ->
                    SubjectAbsenceCard(
                        item = item,
                        dailyAbsences = snapshot.dailyAbsences,
                        filterMode = filterMode,
                        onJumpToDate = onJumpToScheduleDate
                    )
                }
            }
        }
    }
}

@Composable
private fun AbsenceFilterChip(
    label: String,
    selected: Boolean,
    isUnmotivatedChip: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SimeTheme.colors
    val shape = RoundedCornerShape(11.dp)
    val bg = when {
        selected && isUnmotivatedChip -> colors.badgeAbsBg
        selected -> colors.segActiveBg
        else -> colors.surfaceSecondary
    }
    val fg = when {
        selected && isUnmotivatedChip -> colors.badgeAbsText
        selected -> colors.textPrimary
        else -> colors.textSecondary
    }
    val shadowMod = if (selected && !isUnmotivatedChip) {
        val shadowAlpha = if (colors.isDark) 0.42f else 0.09f
        Modifier.shadow(
            elevation = 2.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = shadowAlpha),
            spotColor = Color.Black.copy(alpha = shadowAlpha)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowMod)
            .clip(shape)
            .background(bg, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayAbsenceCard(
    group: DayAbsenceGroup,
    onJumpToDate: (String, String?) -> Unit
) {
    val colors = SimeTheme.colors
    val dateIso = GradeCalculator.parseDisplayDateToIso(group.dateDisplay)
    val dayOfWeekText = if (dateIso != null) {
        runCatching {
            LocalDate.parse(dateIso)
                .dayOfWeek
                .getDisplayName(JavaTimeTextStyle.FULL, Locale("ro", "MD"))
                .replaceFirstChar { it.uppercaseChar() }
        }.getOrNull()
    } else null

    val headerLabel = if (!dayOfWeekText.isNullOrBlank()) {
        "$dayOfWeekText, ${group.dateDisplay}"
    } else {
        group.dateDisplay
    }

    val summaryParts = buildList {
        if (group.unmotivatedCount > 0) add("${group.unmotivatedCount} nemot.")
        if (group.motivatedCount > 0) add("${group.motivatedCount} mot.")
    }.joinToString(" · ")

    SimeCard(contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (dateIso != null) it.clickable { onJumpToDate(dateIso, null) } else it },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = headerLabel,
                color = colors.textPrimary,
                fontSize = 15.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (summaryParts.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                if (group.unmotivatedCount > 0) {
                    EvaluationBadge(
                        text = summaryParts,
                        isAbsent = true,
                        small = true
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceSecondary
                    ) {
                        Text(
                            text = summaryParts,
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            group.items.forEach { abs ->
                val chipBg = if (abs.isMotivated) colors.surfaceSecondary else colors.badgeAbsBg
                val chipText = if (abs.isMotivated) colors.textPrimary else colors.badgeAbsText
                val dotColor = if (abs.isMotivated) colors.textMuted else colors.badgeAbsText

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(chipBg, RoundedCornerShape(10.dp))
                        .let {
                            if (dateIso != null) it.clickable { onJumpToDate(dateIso, abs.subject) } else it
                        }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusDot(dotColor)
                    Text(
                        text = "Ora ${abs.periodNumber} · ${abs.subject}",
                        color = chipText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectAbsenceCard(
    item: SubjectAbsenceSummary,
    dailyAbsences: List<DailyAbsence>,
    filterMode: AbsenceFilterMode,
    onJumpToDate: (String, String?) -> Unit
) {
    val colors = SimeTheme.colors
    var expanded by remember { mutableStateOf(false) }

    val mot = item.sem1Motivated + item.sem2Motivated
    val unmot = item.sem1Unmotivated + item.sem2Unmotivated
    val tot = item.sem1Total + item.sem2Total

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) -90f else 90f,
        label = "subjectAbsenceChevron"
    )

    val subjectAbsences = remember(dailyAbsences, item.subject, filterMode, expanded) {
        if (!expanded) emptyList()
        else {
            val subjKey = GradeCalculator.normalizeSubject(item.subject)
            dailyAbsences
                .filter { abs ->
                    GradeCalculator.normalizeSubject(abs.subject) == subjKey &&
                        when (filterMode) {
                            AbsenceFilterMode.ALL -> true
                            AbsenceFilterMode.UNMOTIVATED -> !abs.isMotivated
                            AbsenceFilterMode.MOTIVATED -> abs.isMotivated
                        }
                }
                .sortedByDescending { it.dateEpochDay }
        }
    }

    SimeCard(
        contentPadding = PaddingValues(16.dp),
        onClick = { expanded = !expanded }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.subject,
                color = colors.textPrimary,
                fontSize = 15.5.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "$tot total",
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(chevronRotation)
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "$unmot ${if (unmot == 1) "nemotivată" else "nemotivate"}",
                color = if (unmot > 0) colors.red else colors.textMuted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "·",
                color = colors.textMuted,
                fontSize = 12.5.sp
            )
            Text(
                text = "$mot ${if (mot == 1) "motivată" else "motivate"}",
                color = colors.textSecondary,
                fontSize = 12.5.sp
            )
        }

        if (tot > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            val motFrac = mot.toFloat() / tot.toFloat()
            val unmotFrac = unmot.toFloat() / tot.toFloat()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(colors.surfaceSecondary),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (unmotFrac > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(unmotFrac)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(99.dp))
                            .background(colors.red)
                    )
                }
                if (motFrac > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(motFrac)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(99.dp))
                            .background(colors.textMuted.copy(alpha = 0.55f))
                    )
                }
            }
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(12.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))
            if (subjectAbsences.isEmpty()) {
                Text(
                    text = "Nu există detalii zilnice sincronizate pentru această disciplină.",
                    color = colors.textMuted,
                    fontSize = 12.sp
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    subjectAbsences.forEach { abs ->
                        val dateIso = GradeCalculator.parseDisplayDateToIso(abs.date)
                        val chipBg = if (abs.isMotivated) colors.surfaceSecondary else colors.badgeAbsBg
                        val chipText = if (abs.isMotivated) colors.textPrimary else colors.badgeAbsText
                        val dotColor = if (abs.isMotivated) colors.textMuted else colors.badgeAbsText

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(chipBg, RoundedCornerShape(10.dp))
                                .let {
                                    if (dateIso != null) it.clickable { onJumpToDate(dateIso, item.subject) } else it
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            StatusDot(dotColor)
                            Text(
                                text = "${GradeCalculator.formatDisplayToShort(abs.date)} · Ora ${abs.periodNumber}",
                                color = chipText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
