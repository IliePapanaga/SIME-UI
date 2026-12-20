package md.sime.agenda.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.DatedGrade
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.model.PortalSnapshot
import md.sime.agenda.model.SubjectEvaluationType
import md.sime.agenda.model.SubjectGrades
import md.sime.agenda.ui.components.EvaluationBadge
import md.sime.agenda.ui.components.HairlineDivider
import md.sime.agenda.ui.components.SegmentedGlassToggle
import md.sime.agenda.ui.components.SimeCard
import md.sime.agenda.ui.components.liquidGlass
import md.sime.agenda.ui.theme.SimeTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradesScreen(
    snapshot: PortalSnapshot?,
    selectedSemester: Int,
    simulatedMarks: Map<String, List<Int>>,
    simulatedQualifiers: Map<String, List<String>> = emptyMap(),
    liveOverallAverage: Double?,
    onSelectSemester: (Int) -> Unit,
    onAddSimulatedMark: (subject: String, mark: Int) -> Unit,
    onRemoveLastSimulatedMark: (subject: String) -> Unit,
    onAddSimulatedQualifier: (subject: String, qualifier: String) -> Unit = { _, _ -> },
    onRemoveLastSimulatedQualifier: (subject: String) -> Unit = {},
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

    val rawSubjects = if (selectedSemester == 1) snapshot.sem1Grades else snapshot.sem2Grades
    val subjects = rawSubjects.map { sub ->
        GradeCalculator.applySimulatedMarks(
            subject = sub,
            simulatedMarks = simulatedMarks[sub.subject].orEmpty(),
            simulatedQualifiers = simulatedQualifiers[sub.subject].orEmpty()
        )
    }
    val hasAnySimulated = simulatedMarks.values.any { it.isNotEmpty() } ||
        simulatedQualifiers.values.any { it.isNotEmpty() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Semester Switcher + Portfolio Overall Average Summary
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SegmentedGlassToggle(
                    options = listOf("Semestrul I", "Semestrul II"),
                    selectedIndex = if (selectedSemester == 1) 0 else 1,
                    onSelect = { onSelectSemester(it + 1) }
                )

                SimeCard(
                    isHighlighted = hasAnySimulated,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasAnySimulated) "MEDIA GENERALĂ · SIMULARE" else "MEDIA GENERALĂ · LIVE",
                                color = colors.textMuted,
                                fontSize = 10.sp,
                                letterSpacing = 1.3.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val gradedCount = subjects.count { it.liveAverage != null }
                            val totalGrades = subjects.sumOf {
                                if (GradeCalculator.isDescriptorOnlySubject(it.subject)) 0
                                else it.numericGrades.size + if (it.teza != null) 1 else 0
                            }
                            val tezaCount = subjects.count {
                                !GradeCalculator.isDescriptorOnlySubject(it.subject) &&
                                    (it.teza != null || !it.tezaRaw?.replace('\u00A0', ' ')?.trim().isNullOrBlank())
                            }
                            val tezaPart = when {
                                tezaCount == 1 -> "  ·  1 teză"
                                tezaCount > 1 -> "  ·  $tezaCount teze"
                                else -> ""
                            }
                            Text(
                                text = "$totalGrades evaluări$tezaPart  ·  $gradedCount discipline cu medie",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = GradeCalculator.formatAverage(liveOverallAverage),
                            color = if (hasAnySimulated) colors.gradeLowMid else colors.textPrimary,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Light
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HairlineDivider()
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSimulatorMode) "Simulator: adaugă note sau calificative"
                            else "Apasă pe o notă pentru a deschide lecția",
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
                                    color = colors.gradeLow,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onResetSimulatedMarks(null) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .liquidGlass(
                                        shape = RoundedCornerShape(7.dp),
                                        backgroundColor = colors.surfaceElevated,
                                        isHighlighted = isSimulatorMode
                                    )
                                    .clickable { isSimulatorMode = !isSimulatorMode }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isSimulatorMode) "Închide simulator" else "Simulare medie",
                                    color = if (isSimulatorMode) colors.gradeLowMid else colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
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
                val hasSimSubject = simulatedMarks[subject.subject].orEmpty().isNotEmpty() ||
                    simulatedQualifiers[subject.subject].orEmpty().isNotEmpty()
                val evalType = GradeCalculator.getEvaluationType(subject, subjects)
                SubjectGradesCard(
                    subject = subject,
                    evaluationType = evalType,
                    isSimExpanded = isSimulatorMode,
                    hasSimulated = hasSimSubject,
                    onAddSimulatedMark = { mark -> onAddSimulatedMark(subject.subject, mark) },
                    onAddSimulatedQualifier = { qual -> onAddSimulatedQualifier(subject.subject, qual) },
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

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectGradesCard(
    subject: SubjectGrades,
    evaluationType: SubjectEvaluationType,
    isSimExpanded: Boolean,
    hasSimulated: Boolean,
    onAddSimulatedMark: (Int) -> Unit,
    onAddSimulatedQualifier: (String) -> Unit,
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
        borderColor = if (hasSimulated) colors.gradeLowMid.copy(alpha = 0.65f) else colors.border,
        contentPadding = PaddingValues(14.dp)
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
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!subject.officialAverage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Medie oficială: ${subject.officialAverage}",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            when (evaluationType) {
                SubjectEvaluationType.QUALIFIER -> {
                    if (!qualifierSummary.isNullOrBlank()) {
                        EvaluationBadge(
                            text = qualifierSummary,
                            isQualifier = true,
                            fontSize = 13.sp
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
                        isDescriptor = true,
                        fontSize = 11.sp
                    )
                }
                SubjectEvaluationType.NUMERIC -> {
                    if (subject.liveAverage != null) {
                        EvaluationBadge(
                            text = GradeCalculator.formatAverage(subject.liveAverage),
                            fontSize = 16.sp,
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

        // Prominent Graded Glass Keycaps (real grades, Teză keycap, then simulated grades)
        if (subject.datedGrades.isNotEmpty() || tezaDisplay != null) {
            Spacer(modifier = Modifier.height(10.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val renderGradeKeycap: @Composable (DatedGrade) -> Unit = { dg ->
                    val isClickable = dg.isSimulated || !dg.dateIso.isNullOrBlank()
                    val numVal = dg.numericValue
                    val (keycapBg, keycapBorder, valueColor) = when {
                        evaluationType == SubjectEvaluationType.DESCRIPTOR_ONLY -> Triple(
                            if (colors.isDark) Color(0xFFA5B4FC).copy(alpha = 0.17f) else Color(0xFF4F46E5).copy(alpha = 0.11f),
                            if (colors.isDark) Color(0xFFA5B4FC).copy(alpha = 0.50f) else Color(0xFF4F46E5).copy(alpha = 0.42f),
                            if (colors.isDark) Color(0xFFC7D2FE) else Color(0xFF3730A3)
                        )
                        dg.isSimulated -> Triple(
                            colors.surfaceElevated,
                            colors.gradeLowMid,
                            colors.gradeLowMid
                        )
                        numVal != null && numVal >= 9 -> Triple(
                            if (colors.isDark) Color(0xFFDEBC85).copy(alpha = 0.18f) else Color(0xFFA6762E).copy(alpha = 0.14f),
                            if (colors.isDark) Color(0xFFE4C38C).copy(alpha = 0.58f) else Color(0xFF9A6E32).copy(alpha = 0.48f),
                            if (colors.isDark) Color(0xFFF9E8C9) else Color(0xFF6E4711)
                        )
                        numVal != null && numVal >= 7 -> Triple(
                            if (colors.isDark) Color(0xFFE2E8F0).copy(alpha = 0.15f) else Color(0xFF0F172A).copy(alpha = 0.09f),
                            if (colors.isDark) Color(0xFFE2E8F0).copy(alpha = 0.45f) else Color(0xFF0F172A).copy(alpha = 0.30f),
                            if (colors.isDark) Color.White else Color(0xFF0F172A)
                        )
                        numVal != null -> Triple(
                            colors.gradeLow.copy(alpha = if (colors.isDark) 0.17f else 0.11f),
                            colors.gradeLow.copy(alpha = if (colors.isDark) 0.55f else 0.44f),
                            if (colors.isDark) Color(0xFFFFB4B4) else Color(0xFF991B1B)
                        )
                        else -> Triple(
                            colors.gradeLowMid.copy(alpha = if (colors.isDark) 0.20f else 0.14f),
                            colors.gradeLowMid.copy(alpha = if (colors.isDark) 0.62f else 0.52f),
                            if (colors.isDark) Color(0xFFF3D9B1) else Color(0xFF784F14)
                        )
                    }
                    val dateLabel = when {
                        dg.isSimulated -> "Sim."
                        !dg.dateDisplay.isNullOrBlank() -> GradeCalculator.formatDisplayToShort(dg.dateDisplay)
                        else -> null
                    }

                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(keycapBg, RoundedCornerShape(9.dp))
                            .border(1.dp, keycapBorder, RoundedCornerShape(9.dp))
                            .let {
                                if (isClickable) it.clickable { onGradeClick(dg) } else it
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = dg.rawText,
                            color = valueColor,
                            fontSize = if (dg.rawText.length > 3) 13.sp else 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!dateLabel.isNullOrBlank()) {
                            Text(
                                text = dateLabel,
                                color = valueColor.copy(alpha = 0.78f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                realGrades.forEach { renderGradeKeycap(it) }

                if (tezaDisplay != null) {
                    val tezaNum = subject.teza?.toDouble() ?: tezaDisplay.replace(',', '.').toDoubleOrNull()
                    val (tezaBg, tezaValueColor) = when {
                        evaluationType == SubjectEvaluationType.DESCRIPTOR_ONLY ->
                            (if (colors.isDark) Color(0xFFA5B4FC).copy(alpha = 0.17f) else Color(0xFF4F46E5).copy(alpha = 0.11f)) to
                                (if (colors.isDark) Color(0xFFC7D2FE) else Color(0xFF3730A3))
                        tezaNum != null && tezaNum >= 9.0 ->
                            (if (colors.isDark) Color(0xFFDEBC85).copy(alpha = 0.18f) else Color(0xFFA6762E).copy(alpha = 0.14f)) to
                                (if (colors.isDark) Color(0xFFF9E8C9) else Color(0xFF6E4711))
                        tezaNum != null && tezaNum >= 7.0 ->
                            (if (colors.isDark) Color(0xFFE2E8F0).copy(alpha = 0.15f) else Color(0xFF0F172A).copy(alpha = 0.09f)) to
                                (if (colors.isDark) Color.White else Color(0xFF0F172A))
                        tezaNum != null ->
                            colors.gradeLow.copy(alpha = if (colors.isDark) 0.17f else 0.11f) to
                                (if (colors.isDark) Color(0xFFFFB4B4) else Color(0xFF991B1B))
                        else ->
                            colors.gradeLowMid.copy(alpha = if (colors.isDark) 0.20f else 0.14f) to
                                (if (colors.isDark) Color(0xFFF3D9B1) else Color(0xFF784F14))
                    }

                    Column(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 56.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(tezaBg, RoundedCornerShape(9.dp))
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    color = tezaValueColor,
                                    topLeft = Offset.Zero,
                                    size = Size(size.width, 2.5.dp.toPx())
                                )
                            }
                            .border(1.5.dp, tezaValueColor, RoundedCornerShape(9.dp))
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = tezaDisplay,
                            color = tezaValueColor,
                            fontSize = if (tezaDisplay.length > 3) 13.sp else 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "TEZĂ",
                            color = tezaValueColor.copy(alpha = 0.95f),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        )
                    }
                }

                simGrades.forEach { renderGradeKeycap(it) }
            }
        } else if (evaluationType == SubjectEvaluationType.DESCRIPTOR_ONLY) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (colors.isDark) Color(0xFFA5B4FC).copy(alpha = 0.17f) else Color(0xFF4F46E5).copy(alpha = 0.11f),
                        RoundedCornerShape(9.dp)
                    )
                    .border(
                        1.dp,
                        if (colors.isDark) Color(0xFFA5B4FC).copy(alpha = 0.50f) else Color(0xFF4F46E5).copy(alpha = 0.42f),
                        RoundedCornerShape(9.dp)
                    )
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Evaluare prin descriptori (fără note sau calificative)",
                    color = if (colors.isDark) Color(0xFFD4DCFF) else Color(0xFF3730A3),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            val emptyText = if (evaluationType == SubjectEvaluationType.QUALIFIER) {
                "Niciun calificativ înregistrat"
            } else {
                "Nicio notă înregistrată"
            }
            Text(
                text = emptyText,
                color = colors.textMuted,
                fontSize = 12.sp
            )
        }

        // Live Simulator Row (Qualifiers for descriptor/art/PE subjects, Numeric marks otherwise; hidden for descriptor-only)
        if (isSimExpanded && evaluationType != SubjectEvaluationType.DESCRIPTOR_ONLY) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceElevated, RoundedCornerShape(8.dp))
                    .border(0.75.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (evaluationType == SubjectEvaluationType.QUALIFIER) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Foarte bine", "Bine", "Suficient").forEach { qualifier ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.background,
                                border = BorderStroke(0.75.dp, colors.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onAddSimulatedQualifier(qualifier) }
                            ) {
                                Text(
                                    text = "+$qualifier",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 9, 8, 7, 6, 5).forEach { mark ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.background,
                                border = BorderStroke(0.75.dp, colors.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onAddSimulatedMark(mark) }
                            ) {
                                Text(
                                    text = "+$mark",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (hasSimulated) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Șterge",
                        color = colors.gradeLow,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onResetSubject)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
