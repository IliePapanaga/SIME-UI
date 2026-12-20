package md.sime.agenda.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.AppUpdateInfo
import md.sime.agenda.model.PortalSnapshot
import md.sime.agenda.model.ThemeMode
import md.sime.agenda.notifications.AppUpdateChecker
import md.sime.agenda.ui.components.GlassIconButton
import md.sime.agenda.ui.components.HairlineDivider
import md.sime.agenda.ui.components.PillToggle
import md.sime.agenda.ui.components.SegmentedGlassToggle
import md.sime.agenda.ui.components.SimeCard
import md.sime.agenda.ui.theme.SimeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DossierSheet(
    snapshot: PortalSnapshot?,
    currentThemeMode: ThemeMode,
    availableUpdate: AppUpdateInfo? = null,
    onSelectTheme: (ThemeMode) -> Unit,
    onSwitchStudent: (String) -> Unit,
    onTestNotification: () -> Unit,
    onLogoutKeepQuickLogin: () -> Unit,
    onLogoutForgetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SimeTheme.colors
    val context = LocalContext.current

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Student Header
            if (snapshot != null) {
                val p = snapshot.profile
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(colors.avatarBg, CircleShape)
                                .border(0.5.dp, colors.hairlineStrong, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.initials.ifBlank { "A" },
                                color = colors.avatarFg,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p.fullName.ifBlank { "Elev" },
                                color = colors.textPrimary,
                                fontSize = 21.sp,
                                letterSpacing = (-0.4).sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (p.schoolName.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = p.schoolName,
                                    color = colors.textSecondary,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    GlassIconButton(
                        onClick = onDismiss,
                        size = 34.dp,
                        contentDescription = "Închide"
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Multi-student switcher (if parent account has >1 child)
                if (snapshot.studentOptions.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Schimbă elevul",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            snapshot.studentOptions.forEach { opt ->
                                PillToggle(
                                    label = opt.name,
                                    selected = opt.isSelected,
                                    onClick = { onSwitchStudent(opt.switchUrl) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Grouped Dossier Details
                val infoRows = listOf(
                    "Clasa" to p.className,
                    "Diriginte" to p.homeroomTeacher,
                    "Cod permanent" to p.permanentCode,
                    "Data nașterii" to p.birthDate,
                    "Adresa școlii" to p.schoolAddress,
                    "Telefon" to p.schoolPhone
                ).filter { it.second.isNotBlank() }

                if (infoRows.isNotEmpty()) {
                    SimeCard(
                        backgroundColor = colors.surfaceSecondary,
                        contentPadding = PaddingValues(0.dp),
                        cornerRadius = 18.dp
                    ) {
                        infoRows.forEachIndexed { idx, (label, value) ->
                            DossierRow(label = label, value = value)
                            if (idx < infoRows.lastIndex) {
                                HairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }

            // Aspect / Theme Mode Switcher (Sistem, Întunecat, Luminos)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Aspect",
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 4.dp)
                )
                SegmentedGlassToggle(
                    options = ThemeMode.entries.map { it.label },
                    selectedIndex = ThemeMode.entries.indexOf(currentThemeMode).coerceAtLeast(0),
                    onSelect = { onSelectTheme(ThemeMode.entries[it]) }
                )
            }

            // Tonal action buttons (Update + Notification test)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val updateUrl = availableUpdate?.downloadUrl ?: AppUpdateChecker.APK_LATEST_URL
                val updateLabel = if (availableUpdate != null) {
                    val ver = if (availableUpdate.versionName == "nouă") "" else " v${availableUpdate.versionName}"
                    "Instalează actualizarea$ver"
                } else {
                    "Verifică / Descarcă actualizare (GitHub)"
                }

                DossierTonalButton(
                    text = updateLabel,
                    containerColor = if (availableUpdate != null) colors.badgeQualBg else colors.surfaceSecondary,
                    contentColor = if (availableUpdate != null) colors.badgeQualText else colors.textPrimary,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updateUrl)))
                        }
                    }
                )

                DossierTonalButton(
                    text = "Testează notificarea pentru Mesaje",
                    containerColor = colors.surfaceSecondary,
                    contentColor = colors.textPrimary,
                    onClick = onTestNotification
                )
            }

            // Teachers Directory
            if (snapshot != null && snapshot.teachers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Discipline și profesori",
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 4.dp)
                    )

                    SimeCard(
                        backgroundColor = colors.surfaceSecondary,
                        contentPadding = PaddingValues(0.dp),
                        cornerRadius = 18.dp
                    ) {
                        snapshot.teachers.forEachIndexed { idx, row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.subject,
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = row.teacherName,
                                    color = colors.textSecondary,
                                    fontSize = 13.5.sp,
                                    textAlign = TextAlign.End
                                )
                            }
                            if (idx < snapshot.teachers.lastIndex) {
                                HairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }

            // Account Logout Actions
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DossierTonalButton(
                    text = "Deconectare (păstrează login rapid)",
                    containerColor = colors.surfaceSecondary,
                    contentColor = colors.textPrimary,
                    onClick = onLogoutKeepQuickLogin
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onLogoutForgetAll)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Șterge datele și parola salvată",
                        color = colors.badgeLowText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DossierRow(label: String, value: String) {
    val colors = SimeTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 13.5.sp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun DossierTonalButton(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}
