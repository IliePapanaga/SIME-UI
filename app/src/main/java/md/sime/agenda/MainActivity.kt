package md.sime.agenda

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import md.sime.agenda.model.ThemeMode
import md.sime.agenda.notifications.NotificationHelper
import md.sime.agenda.ui.AppTab
import md.sime.agenda.ui.MainViewModel
import md.sime.agenda.ui.components.GlassAvatarPill
import md.sime.agenda.ui.components.GlassIconButton
import md.sime.agenda.ui.components.HairlineDivider
import md.sime.agenda.ui.components.PillToggle
import md.sime.agenda.ui.components.liquidGlassControl
import md.sime.agenda.ui.screens.AbsencesScreen
import md.sime.agenda.ui.screens.DossierSheet
import md.sime.agenda.ui.screens.GradesScreen
import md.sime.agenda.ui.screens.HomeScreen
import md.sime.agenda.ui.screens.LessonDetailSheet
import md.sime.agenda.ui.screens.LoginScreen
import md.sime.agenda.ui.screens.MessagesScreen
import md.sime.agenda.ui.screens.ScheduleScreen
import md.sime.agenda.ui.theme.SimeAgendaTheme
import md.sime.agenda.ui.theme.SimeTheme
import java.time.LocalDate

private val RO_DAYS_FULL = listOf(
    "Duminică", "Luni", "Marți", "Miercuri", "Joi", "Vineri", "Sâmbătă"
)

private val RO_MONTHS_LOWER = listOf(
    "ianuarie", "februarie", "martie", "aprilie", "mai", "iunie",
    "iulie", "august", "septembrie", "octombrie", "noiembrie", "decembrie"
)

private fun formatRomanianTodaySubtitle(): String {
    val today = LocalDate.now()
    val dayName = RO_DAYS_FULL[today.dayOfWeek.value % 7]
    val monthName = RO_MONTHS_LOWER[today.monthValue - 1]
    return "$dayName, ${today.dayOfMonth} $monthName"
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntentTab(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkBars = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(darkBars) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkBars) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkBars) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            CompositionLocalProvider(
                androidx.lifecycle.compose.LocalLifecycleOwner provides this@MainActivity
            ) {
                SimeAgendaTheme(themeMode = themeMode) {
                    SimeAppRoot(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntentTab(intent)
    }

    private fun handleIntentTab(intent: Intent?) {
        val target = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_TAB)
        viewModel.handleDeepLinkTab(target)
    }
}

@Composable
private fun SimeAppRoot(viewModel: MainViewModel) {
    val isLoggedIn by viewModel.isLoggedIn.collectAsStateWithLifecycle()
    val savedCredentials by viewModel.savedCredentials.collectAsStateWithLifecycle()
    val loginLoading by viewModel.loginLoading.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()

    if (!isLoggedIn) {
        LoginScreen(
            savedCredentials = savedCredentials,
            isLoading = loginLoading,
            errorMessage = loginError,
            onLogin = viewModel::login,
            onOneTapLogin = viewModel::oneTapLogin
        )
        return
    }

    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val scheduleEvents by viewModel.scheduleEvents.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val completedHomeworkIds by viewModel.completedHomeworkIds.collectAsStateWithLifecycle()
    val selectedScheduleDateIso by viewModel.selectedScheduleDateIso.collectAsStateWithLifecycle()
    val highlightedSubject by viewModel.highlightedLessonSubject.collectAsStateWithLifecycle()
    val selectedSemester by viewModel.selectedSemester.collectAsStateWithLifecycle()
    val simulatedMarks by viewModel.simulatedMarks.collectAsStateWithLifecycle()
    val simulatedQualifiers by viewModel.simulatedQualifiers.collectAsStateWithLifecycle()
    val simulatedTezas by viewModel.simulatedTezas.collectAsStateWithLifecycle()
    val liveOverallAverage by viewModel.liveOverallAverage.collectAsStateWithLifecycle()
    val absenceSortMode by viewModel.absenceSortMode.collectAsStateWithLifecycle()
    val absenceFilterMode by viewModel.absenceFilterMode.collectAsStateWithLifecycle()
    val lessonDetailState by viewModel.lessonDetailState.collectAsStateWithLifecycle()
    val showDossierSheet by viewModel.showDossierSheet.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()

    val colors = SimeTheme.colors
    val isModalOpen = showDossierSheet || lessonDetailState != null
    val modalBlurRadius by animateDpAsState(
        targetValue = if (isModalOpen) 14.dp else 0.dp,
        label = "modalBlur"
    )
    val contentBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && modalBlurRadius > 0.dp) {
        Modifier.blur(radius = modalBlurRadius)
    } else {
        Modifier
    }

    val profile = snapshot?.profile
    val subtitle = when (selectedTab) {
        AppTab.HOME -> formatRomanianTodaySubtitle()
        AppTab.SCHEDULE -> profile?.className?.takeIf { it.isNotBlank() }?.let { "Clasa $it" } ?: "Săptămânal"
        AppTab.GRADES -> "Semestrul ${if (selectedSemester == 1) "I" else "II"}"
        AppTab.ABSENCES -> profile?.className?.takeIf { it.isNotBlank() }?.let { "Clasa $it" } ?: "Situație semestrială"
        AppTab.MESSAGES -> profile?.shortName?.ifBlank { profile.fullName }?.ifBlank { "Profesori" } ?: "Profesori"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Layer 1: TopBar + Tab Content (blurred on API 31+ when a modal sheet is open)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(contentBlurModifier)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.glassTopbarBg)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = subtitle,
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = selectedTab.label,
                            color = colors.textPrimary,
                            fontSize = 30.sp,
                            letterSpacing = (-0.65).sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassIconButton(
                            onClick = { viewModel.refresh(prefetchCalendar = true) },
                            enabled = !isSyncing,
                            contentDescription = "Actualizează"
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 1.8.dp,
                                    color = colors.textPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Actualizează",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        val initials = profile?.initials?.ifBlank { "AE" } ?: "AE"
                        val classLabel = profile?.className?.takeIf { it.isNotBlank() }
                        GlassAvatarPill(
                            initials = initials,
                            label = classLabel,
                            onClick = viewModel::openDossierSheet
                        )
                    }
                }

                val studentOpts = snapshot?.studentOptions.orEmpty()
                if (studentOpts.size > 1) {
                    val formattedNames = studentOpts.map { opt ->
                        opt.name.trim().lowercase().split(Regex("\\s+"))
                            .filter { it.isNotBlank() }
                            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                    }
                    val firstWord = formattedNames.firstOrNull()?.substringBefore(" ")
                    val shareSurname = !firstWord.isNullOrBlank() && formattedNames.all {
                        val parts = it.split(" ")
                        parts.size >= 2 && parts[0] == firstWord
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        studentOpts.forEachIndexed { idx, opt ->
                            val label = if (shareSurname) {
                                formattedNames[idx].substringAfter(" ").ifBlank { formattedNames[idx] }
                            } else {
                                formattedNames[idx]
                            }
                            PillToggle(
                                label = label,
                                selected = opt.isSelected,
                                onClick = {
                                    if (!opt.isSelected && !isSyncing) {
                                        viewModel.switchStudent(opt.switchUrl)
                                    }
                                }
                            )
                        }
                    }
                }

                if (!syncError.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.badgeLowBg)
                                .clickable { viewModel.dismissSyncError() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = syncError ?: "",
                                color = colors.badgeLowText,
                                fontSize = 12.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Închide",
                                color = colors.badgeLowText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                val updateBanner = availableUpdate
                if (updateBanner != null) {
                    HairlineDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceElevated)
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(updateBanner.downloadUrl))
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val verLabel = if (updateBanner.versionName == "nouă") {
                            "Actualizare nouă disponibilă"
                        } else {
                            "Actualizare disponibilă · v${updateBanner.versionName}"
                        }
                        Text(
                            text = verLabel,
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Instalează ›",
                            color = colors.badgeQualText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                HairlineDivider()
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                    AppTab.HOME -> HomeScreen(
                        snapshot = snapshot,
                        scheduleEvents = scheduleEvents,
                        liveOverallAverage = liveOverallAverage,
                        selectedSemester = selectedSemester,
                        completedHomeworkIds = completedHomeworkIds,
                        onToggleHomework = viewModel::toggleHomeworkDone,
                        onJumpToScheduleDate = { dateIso, subj ->
                            viewModel.jumpToScheduleDate(dateIso, subj, openDetailAutomatically = subj != null)
                        },
                        onOpenGrades = { viewModel.selectTab(AppTab.GRADES) },
                        onOpenAbsences = { viewModel.selectTab(AppTab.ABSENCES) },
                        onOpenLessonDetail = viewModel::openLessonDetail
                    )
                    AppTab.SCHEDULE -> ScheduleScreen(
                        scheduleEvents = scheduleEvents,
                        selectedDateIso = selectedScheduleDateIso,
                        highlightedSubject = highlightedSubject,
                        onSelectDate = viewModel::selectScheduleDate,
                        onOpenLessonDetail = viewModel::openLessonDetail
                    )
                    AppTab.GRADES -> GradesScreen(
                        snapshot = snapshot,
                        selectedSemester = selectedSemester,
                        simulatedMarks = simulatedMarks,
                        simulatedQualifiers = simulatedQualifiers,
                        simulatedTezas = simulatedTezas,
                        liveOverallAverage = liveOverallAverage,
                        onSelectSemester = viewModel::selectSemester,
                        onAddSimulatedMark = viewModel::addSimulatedMark,
                        onRemoveLastSimulatedMark = viewModel::removeLastSimulatedMark,
                        onAddSimulatedQualifier = viewModel::addSimulatedQualifier,
                        onRemoveLastSimulatedQualifier = viewModel::removeLastSimulatedQualifier,
                        onToggleSimulatedTeza = viewModel::toggleSimulatedTeza,
                        onClearSimulatedTeza = viewModel::clearSimulatedTeza,
                        onResetSimulatedMarks = viewModel::resetSimulatedMarks,
                        onJumpToScheduleDate = { dateIso, subj ->
                            viewModel.jumpToScheduleDate(dateIso, subj, openDetailAutomatically = true)
                        }
                    )
                    AppTab.ABSENCES -> AbsencesScreen(
                        snapshot = snapshot,
                        sortMode = absenceSortMode,
                        filterMode = absenceFilterMode,
                        onSelectSortMode = viewModel::setAbsenceSortMode,
                        onSelectFilterMode = viewModel::setAbsenceFilterMode,
                        onJumpToScheduleDate = { dateIso, subj ->
                            viewModel.jumpToScheduleDate(dateIso, subj, openDetailAutomatically = false)
                        }
                    )
                    AppTab.MESSAGES -> MessagesScreen(
                        snapshot = snapshot,
                        hasNotificationPermission = hasNotifPermission,
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onJumpToScheduleDate = { dateIso, subj ->
                            viewModel.jumpToScheduleDate(dateIso, subj, openDetailAutomatically = subj != null)
                        }
                    )
                }
            }
        }

        // Layer 2: Floating Liquid Glass Capsule Bottom Navigation (compact icon-only island)
        val capsuleShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .then(contentBlurModifier)
                .liquidGlassControl(shape = capsuleShape)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val icon = when (tab) {
                    AppTab.HOME -> if (isSelected) Icons.Filled.Home else Icons.Outlined.Home
                    AppTab.SCHEDULE -> if (isSelected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
                    AppTab.GRADES -> if (isSelected) Icons.Filled.School else Icons.Outlined.School
                    AppTab.ABSENCES -> if (isSelected) Icons.Filled.EventBusy else Icons.Outlined.EventBusy
                    AppTab.MESSAGES -> if (isSelected) Icons.Filled.Mail else Icons.Outlined.MailOutline
                }
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 42.dp)
                        .clip(capsuleShape)
                        .then(
                            if (isSelected) Modifier.background(colors.glassActivePill, capsuleShape)
                            else Modifier
                        )
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                            contentDescription = tab.label
                        }
                        .clickable { viewModel.selectTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) colors.textPrimary else colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }

    if (showDossierSheet) {
        DossierSheet(
            snapshot = snapshot,
            currentThemeMode = themeMode,
            availableUpdate = availableUpdate,
            onSelectTheme = viewModel::setThemeMode,
            onSwitchStudent = viewModel::switchStudent,
            onTestNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.triggerTestNotification()
                }
            },
            onLogoutKeepQuickLogin = { viewModel.logout(forgetSavedCredentials = false) },
            onLogoutForgetAll = { viewModel.logout(forgetSavedCredentials = true) },
            onDismiss = viewModel::closeDossierSheet
        )
    }

    val currentLessonDetail = lessonDetailState
    if (currentLessonDetail != null) {
        LessonDetailSheet(
            state = currentLessonDetail,
            onDismiss = viewModel::closeLessonDetail
        )
    }
}
