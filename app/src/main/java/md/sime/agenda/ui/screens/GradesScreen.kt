package md.sime.agenda.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.DatedGrade
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.model.PortalSnapshot
import md.sime.agenda.model.SubjectEvaluationType
import md.sime.agenda.model.SubjectGrades
import md.sime.agenda.ui.components.EvaluationBadge
import md.sime.agenda.ui.components.GlassPillButton
import md.sime.agenda.ui.components.HairlineDivider
import md.sime.agenda.ui.components.SegmentedGlassToggle
import md.sime.agenda.ui.components.SimeCard
import md.sime.agenda.ui.theme.SimeTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradesScreen(
    snapshot: PortalSnapshot?,
    selectedSemester: Int,
    simulatedMarks: Map<String, List<Int>>,
    simulatedQualifiers: Map<String, List<String>> = emptyMap(),
    simulatedTezas: Map<String, Int> = emptyMap(),
    liveOverallAverage: Double?,
    onSelectSemester: (Int) -> Unit,
    onAddSimulatedMark: (subject: String, mark: Int) -> Unit,
    onRemoveLastSimulatedMark: (subject: String) -> Unit,
    onAddSimulatedQualifier: (subject: String, qualifier: String) -> Unit = { _, _ -> },
    onRemoveLastSimulatedQualifier: (subject: String) -> Unit = {},
    onToggleSimulatedTeza: (subject: String, mark: Int) -> Unit = { _, _ -> },
    onClearSimulatedTeza: (subject: String) -> Unit = {},
    onResetSimulatedMarks: (subject: String?) -> Unit,
    onJumpToScheduleDate: (dateIso: String, subject: String) -> Unit
) {
    val colors = SimeTheme.colors
    var isSimulatorMode by remember { mutableStateOf(false) }

    if (snapshot == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
            contentAlignment = Alignment.Center
        ) {
            Text("Se încarcă notele...", color = colors.textSecondary, fontSize = 14.sp)
        }
        return
    }

    val allSubjects = snapshot.sem1Grades + snapshot.sem2Grades
    val allowTezaSim = GradeCalculator.supportsTezaSimulation(snapshot.profile, allSubjects)
    val effectiveSimulatedTezas = if (allowTezaSim) simulatedTezas else emptyMap()

    val rawSubjects = if (selectedSemester == 1) snapshot.sem1Grades else snapshot.sem2Grades
    val subjects = rawSubjects.map { sub ->
        GradeCalculator.applySimulatedMarks(
            subject = sub,
            simulatedMarks = simulatedMarks[sub.subject].orEmpty(),
            simulatedQualifiers = simulatedQualifiers[sub.subject].orEmpty(),
            simulatedTeza = effectiveSimulatedTezas[sub.subject]
        )
    }
    val hasAnySimulated = simulatedMarks.values.any { it.isNotEmpty() } ||
        simulatedQualifiers.values.any { it.isNotEmpty() } ||
        effectiveSimulatedTezas.isNotEmpty()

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
        // Semester Switcher + Hero Overall Average Summary
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SegmentedGlassToggle(
                    options = listOf("Semestrul I", "Semestrul II"),
                    selectedIndex = if (selectedSemester == 1) 0 else 1,
                    onSelect = { onSelectSemester(it + 1) }
                )

                SimeCard(
                    isHighlighted = hasAnySimulated,
                    borderColor = if (hasAnySimulated) colors.cardBorderSim else null,
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasAnySimulated) "Media generală (simulare)" else "Media generală",
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val gradedCount = subjects.count { it.liveAverage != null }
                            val totalGrades = subjects.sumOf {
                                if (GradeCalculator.isDescriptorOnlySubject(it.subject)) 0
                                else {
                                    val effTeza = effectiveSimulatedTezas[it.subject] ?: it.teza
                                    it.numericGrades.size + if (effTeza != null) 1 else 0
                                }
                            }
                            val tezaCount = subjects.count {
                                !GradeCalculator.isDescriptorOnlySubject(it.subject) &&
                                    (effectiveSimulatedTezas[it.subject] != null ||
                                        it.teza != null ||
                                        !it.tezaRaw?.replace('\u00A0', ' ')?.trim().isNullOrBlank())
                            }
                            val tezaPart = when {
                                tezaCount == 1 -> " · 1 teză"
                                tezaCount > 1 -> " · $tezaCount teze"
                                else -> ""
                            }
                            Text(
                                text = "$totalGrades evaluări$tezaPart · $gradedCount discipline",
                                color = colors.textMuted,
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = GradeCalculator.formatAverage(liveOverallAverage),
                            style = TextStyle(
                                color = if (hasAnySimulated) colors.badgeQualText else colors.textPrimary,
                                fontSize = 40.sp,
                                lineHeight = 42.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-1.5).sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HairlineDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isSimulatorMode && allowTezaSim ->
                                    "Adaugă note sau o teză pentru a vedea impactul"
                                isSimulatorMode ->
                                    "Adaugă note pentru a vedea impactul asupra mediei"
                                else ->
                                    "Apasă pe o notă datată pentru a deschide lecția"
                            },
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hasAnySimulated) {
                                Text(
                                    text = "Resetează",
                                    color = colors.badgeLowText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onResetSimulatedMarks(null) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            GlassPillButton(
                                text = if (isSimulatorMode) "Închide simulator" else "Simulare medie",
                                isSimOn = isSimulatorMode,
                                onClick = { isSimulatorMode = !isSimulatorMode }
                            )
                        }
                    }
                }
            }
        }

        if (subjects.isEmpty()) {
            item {
                SimeCard {
                    Text(
                        text = "Nu sunt evaluări pentru Semestrul $selectedSemester.",
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            items(subjects, key = { "${it.semester}_${it.subject}" }) { subject ->
                val simTeza = effectiveSimulatedTezas[subject.subject]
                val hasSimSubject = simulatedMarks[subject.subject].orEmpty().isNotEmpty() ||
                    simulatedQualifiers[subject.subject].orEmpty().isNotEmpty() ||
                    simTeza != null
                val evalType = GradeCalculator.getEvaluationType(subject, subjects)
                SubjectGradesCard(
                    subject = subject,
                    evaluationType = evalType,
                    isSimExpanded = isSimulatorMode,
                    allowTezaSim = allowTezaSim,
                    hasSimulated = hasSimSubject,
                    simulatedTeza = simTeza,
                    onAddSimulatedMark = { mark -> onAddSimulatedMark(subject.subject, mark) },
                    onAddSimulatedQualifier = { qual -> onAddSimulatedQualifier(subject.subject, qual) },
                    onToggleSimulatedTeza = { mark -> onToggleSimulatedTeza(subject.subject, mark) },
                    onClearSimulatedTeza = { onClearSimulatedTeza(subject.subject) },
                    onResetSubject = { onResetSimulatedMarks(subject.subject) },
                    onGradeClick = { dg ->
                        if (dg.isSimulated) {
                            if (dg.numericValue == null) {
                                onRemoveLastSimulatedQualifier(subject.subject)
                            } else {
                                onRemoveLastSimulatedMark(subject.subject)
                            }
                        } else if (!dg.dateIso.isNullOrBlank()) {
                            onJumpToScheduleDate(dg.dateIso, subject.subject)
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectGradesCard(
    subject: SubjectGrades,
    evaluationType: SubjectEvaluationType,
    isSimExpanded: Boolean,
    allowTezaSim: Boolean,
    hasSimulated: Boolean,
    simulatedTeza: Int?,
    onAddSimulatedMark: (Int) -> Unit,
    onAddSimulatedQualifier: (String) -> Unit,
    onToggleSimulatedTeza: (Int) -> Unit,
    onClearSimulatedTeza: () -> Unit,
    onResetSubject: () -> Unit,
    onGradeClick: (DatedGrade) -> Unit
) {
    val colors = SimeTheme.colors
    val qualifierSummary = if (evaluationType == SubjectEvaluationType.QUALIFIER) {
        GradeCalculator.calculateQualifierSummary(subject.qualifiers, subject.officialAverage)
    } else {
        null
    }

    SimeCard(
        isHighlighted = hasSimulated,
        borderColor = if (hasSimulated) colors.cardBorderSim else null,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)
    ) {
        // Header row: Subject + live average / qualifier summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.subject,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    letterSpacing = (-0.25).sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!subject.officialAverage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Medie oficială: ${subject.officialAverage}",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            when (evaluationType) {
                SubjectEvaluationType.QUALIFIER -> {
                    if (!qualifierSummary.isNullOrBlank()) {
                        EvaluationBadge(
                            text = qualifierSummary,
                            isQualifier = true
                        )
                    } else {
                        Text(
                            text = "—",
                            color = colors.textMuted,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                SubjectEvaluationType.DESCRIPTOR_ONLY -> {
                    EvaluationBadge(
                        text = "Descriptori",
                        isDescriptor = true
                    )
                }
                SubjectEvaluationType.NUMERIC -> {
                    if (subject.liveAverage != null) {
                        EvaluationBadge(
                            text = GradeCalculator.formatAverage(subject.liveAverage),
                            fontSize = 15.sp,
                            paddingValues = PaddingValues(horizontal = 11.dp, vertical = 5.dp)
                        )
                    } else {
                        Text(
                            text = "—",
                            color = colors.textMuted,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        val tezaDisplay = subject.tezaRaw?.replace('\u00A0', ' ')?.trim()?.takeIf { it.isNotBlank() }
            ?: subject.teza?.toString()
        val realGrades = subject.datedGrades.filterNot { it.isSimulated }
        val simGrades = subject.datedGrades.filter { it.isSimulated }

        val activeSimTeza = if (allowTezaSim && evaluationType == SubjectEvaluationType.NUMERIC) simulatedTeza else null

        // Borderless Tinted Grade Keycaps (real grades, preserved Teză keycap, simulated Teză, then dashed simulated keycaps)
        if (subject.datedGrades.isNotEmpty() || tezaDisplay != null || activeSimTeza != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val renderGradeKeycap: @Composable (DatedGrade) -> Unit = { dg ->
                    val isClickable = dg.isSimulated || !dg.dateIso.isNullOrBlank()
                    val numVal = dg.numericValue
                    val (keycapBg, valueColor) = when {
                        evaluationType == SubjectEvaluationType.DESCRIPTOR_ONLY ->
                            colors.badgeDescBg to colors.badgeDescText
                        dg.isSimulated ->
                            Color.Transparent to colors.badgeQualText
                        numVal != null && numVal >= 9 ->
                            colors.badgeHighBg to colors.badgeHighText
                        numVal != null && numVal >= 7 ->
                            colors.badgeMidBg to colors.badgeMidText
                        numVal != null ->
                            colors.badgeLowBg to colors.badgeLowText
                        else ->
                            colors.badgeQualBg to colors.badgeQualText
                    }
                    val dateLabel = when {
                        dg.isSimulated -> "Sim."
                        !dg.dateDisplay.isNullOrBlank() -> GradeCalculator.formatDisplayToShort(dg.dateDisplay)
                        else -> null
                    }
                    val keycapShape = RoundedCornerShape(12.dp)
                    val dashedColor = colors.badgeQualText

                    Column(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp)
                            .clip(keycapShape)
                            .background(keycapBg, keycapShape)
                            .then(
                                if (dg.isSimulated) {
                                    Modifier.drawBehind {
                                        val strokeWidth = 1.5.dp.toPx()
                                        val inset = strokeWidth / 2f
                                        val cornerPx = 12.dp.toPx()
                                        drawRoundRect(
                                            color = dashedColor,
                                            topLeft = Offset(inset, inset),
                                            size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                            cornerRadius = CornerRadius(cornerPx, cornerPx),
                                            style = Stroke(
                                                width = strokeWidth,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                                            )
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .let {
                                if (isClickable) it.clickable { onGradeClick(dg) } else it
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = dg.rawText,
                            style = TextStyle(
                                color = valueColor,
                                fontSize = if (dg.rawText.length > 3) 13.sp else 17.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        if (!dateLabel.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dateLabel,
                                color = valueColor.copy(alpha = 0.78f),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                realGrades.forEach { renderGradeKeycap(it) }

                if (tezaDisplay != null) {
                    val isTezaOverridden = activeSimTeza != null
                    val tezaNum = subject.teza?.toDouble() ?: tezaDisplay.replace(',', '.').toDoubleOrNull()
                    val (tezaBg, tezaValueColor) = when {
                        evaluationType == SubjectEvaluationType.DESCRIPTOR_ONLY ->
                            colors.badgeDescBg to colors.badgeDescText
                        tezaNum != null && tezaNum >= 9.0 ->
                            colors.badgeHighBg to colors.badgeHighText
                        tezaNum != null && tezaNum >= 7.0 ->
                            colors.badgeMidBg to colors.badgeMidText
                        tezaNum != null ->
                            colors.badgeLowBg to colors.badgeLowText
                        else ->
                            colors.badgeQualBg to colors.badgeQualText
                    }
                    val tezaShape = RoundedCornerShape(12.dp)

                    Surface(
                        shape = tezaShape,
                        color = tezaBg,
                        border = BorderStroke(1.5.dp, tezaValueColor),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 58.dp)
                            .alpha(if (isTezaOverridden) 0.42f else 1f)
                    ) {
                        Column(
                            modifier = Modifier
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        color = tezaValueColor,
                                        topLeft = Offset.Zero,
                                        size = Size(size.width, 2.5.dp.toPx())
                                    )
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tezaDisplay,
                                style = TextStyle(
                                    color = tezaValueColor,
                                    fontSize = if (tezaDisplay.length > 3) 13.sp else 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp,
                                    textDecoration = if (isTezaOverridden) TextDecoration.LineThrough else TextDecoration.None,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "TEZĂ",
                                color = tezaValueColor.copy(alpha = 0.95f),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            )
                        }
                    }
                }

                if (activeSimTeza != null) {
                    val simTezaShape = RoundedCornerShape(12.dp)
                    val simTezaColor = colors.badgeQualText
                    Column(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 64.dp)
                            .clip(simTezaShape)
                            .drawBehind {
                                val strokeWidth = 1.5.dp.toPx()
                                val inset = strokeWidth / 2f
                                val cornerPx = 12.dp.toPx()
                                drawRoundRect(
                                    color = simTezaColor,
                                    topLeft = Offset(inset, inset),
                                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                    style = Stroke(
                                        width = strokeWidth,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                                    )
                                )
                                drawRect(
                                    color = simTezaColor,
                                    topLeft = Offset(cornerPx * 0.45f, 0f),
                                    size = Size(size.width - cornerPx * 0.9f, 2.5.dp.toPx())
                                )
                            }
                            .clickable(onClick = onClearSimulatedTeza)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = activeSimTeza.toString(),
                            style = TextStyle(
                                color = simTezaColor,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "TEZĂ SIM.",
                            color = simTezaColor.copy(alpha = 0.9f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        )
                    }
                }

                simGrades.forEach { renderGradeKeycap(it) }
            }
        } else if (evaluationType == SubjectEvaluationType.DESCRIPTOR_ONLY) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.badgeDescBg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 13.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Evaluare prin descriptori",
                    color = colors.badgeDescText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            val emptyText = if (evaluationType == SubjectEvaluationType.QUALIFIER) {
                "Niciun calificativ înregistrat"
            } else {
                "Nicio notă înregistrată"
            }
            Text(
                text = emptyText,
                color = colors.textMuted,
                fontSize = 12.5.sp
            )
        }

        // Live Simulator Panel (hidden for descriptor-only subjects)
        if (isSimExpanded && evaluationType != SubjectEvaluationType.DESCRIPTOR_ONLY) {
            Spacer(modifier = Modifier.height(12.dp))
            if (evaluationType == SubjectEvaluationType.QUALIFIER) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(colors.surfaceSecondary, RoundedCornerShape(13.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Foarte bine", "Bine", "Suficient").forEach { qualifier ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surface,
                                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onAddSimulatedQualifier(qualifier) }
                            ) {
                                Text(
                                    text = "+$qualifier",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    if (hasSimulated) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Șterge",
                            color = colors.badgeLowText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onResetSubject)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            } else if (!allowTezaSim) {
                val simOptions = listOf(10, 9, 8, 7, 6, 5)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(colors.surfaceSecondary, RoundedCornerShape(13.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        simOptions.forEach { mark ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surface,
                                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onAddSimulatedMark(mark) }
                            ) {
                                Text(
                                    text = "+$mark",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }
                    }
                    if (hasSimulated) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Șterge",
                            color = colors.badgeLowText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onResetSubject)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            } else {
                val simOptions = listOf(10, 9, 8, 7, 6, 5)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(colors.surfaceSecondary, RoundedCornerShape(13.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: Regular marks (+10..+5)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Notă",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(34.dp)
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            simOptions.forEach { mark ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.surface,
                                    shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onAddSimulatedMark(mark) }
                                ) {
                                    Text(
                                        text = "+$mark",
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    HairlineDivider()

                    // Row 2: Teză grade (single-slot toggle, 50% weight)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.width(34.dp)) {
                            Text(
                                text = "Teză",
                                color = if (activeSimTeza != null) colors.badgeQualText else colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (activeSimTeza != null) FontWeight.SemiBold else FontWeight.Medium
                            )
                            Text(
                                text = "50%",
                                color = colors.textMuted,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            simOptions.forEach { mark ->
                                val isActiveTeza = activeSimTeza == mark
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isActiveTeza) colors.badgeQualBg else colors.surface,
                                    border = if (isActiveTeza) BorderStroke(1.dp, colors.orange.copy(alpha = 0.6f)) else null,
                                    shadowElevation = if (colors.isDark || isActiveTeza) 0.dp else 1.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onToggleSimulatedTeza(mark) }
                                ) {
                                    Text(
                                        text = mark.toString(),
                                        color = if (isActiveTeza) colors.badgeQualText else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (isActiveTeza) FontWeight.Bold else FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (hasSimulated) {
                        HairlineDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val hintText = when {
                                activeSimTeza != null && tezaDisplay != null ->
                                    "Teza reală ($tezaDisplay) e înlocuită temporar"
                                activeSimTeza != null ->
                                    "Teza contează 50% din medie"
                                else ->
                                    "Apasă pe o notă simulată pentru a o șterge"
                            }
                            Text(
                                text = hintText,
                                color = colors.textMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Șterge",
                                color = colors.badgeLowText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onResetSubject)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
