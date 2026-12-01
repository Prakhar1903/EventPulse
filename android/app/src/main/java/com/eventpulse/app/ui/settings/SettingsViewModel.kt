package com.eventpulse.app.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventpulse.app.alarm.AlarmReceiver
import com.eventpulse.app.capture.EventNotificationListener
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.MonitoredAppEntity
import com.eventpulse.app.data.local.StudentProfile
import com.eventpulse.app.data.local.StudentProfilePrefs
import com.eventpulse.app.data.repository.EventRepository
import com.eventpulse.app.util.DateTimeUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class SimulatorPreset(val label: String) {
    NEXACLOUD_DRIVE("NexaCloud Campus Drive (Cloud SE - ₹24 LPA)"),
    PLACEMENT_DRIVE("Google Campus Drive (SE - ₹32 LPA)"),
    HACKATHON("Hackathon (MLH Global Hack)"),
    WORKSHOP("Tech Workshop (AWS Cloud & GenAI)"),
    CODING_CONTEST("Coding Contest (Codeforces Div. 2)"),
    CAREER_FAIR("Career Fair (TechCrunch 2027)")
}

data class InstalledAppInfo(
    val packageName: String,
    val appName: String
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: EventRepository
) : ViewModel() {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val monitoredApps: StateFlow<List<MonitoredAppEntity>> = repository.getMonitoredApps()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _notificationAccessPermitted = MutableStateFlow(checkNotificationAccessPermission())
    val notificationAccessPermitted: StateFlow<Boolean> = _notificationAccessPermitted.asStateFlow()

    private val _exactAlarmPermitted = MutableStateFlow(checkExactAlarmPermission())
    val exactAlarmPermitted: StateFlow<Boolean> = _exactAlarmPermitted.asStateFlow()

    private val _fsiPermitted = MutableStateFlow(checkFsiPermission())
    val fsiPermitted: StateFlow<Boolean> = _fsiPermitted.asStateFlow()

    private val _postNotificationsPermitted = MutableStateFlow(checkPostNotificationsPermission())
    val postNotificationsPermitted: StateFlow<Boolean> = _postNotificationsPermitted.asStateFlow()

    private val _isInitialPrefsLoaded = MutableStateFlow(false)
    val isInitialPrefsLoaded: StateFlow<Boolean> = _isInitialPrefsLoaded.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(false)
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _stage1OffsetMinutes = MutableStateFlow(120)
    val stage1OffsetMinutes: StateFlow<Int> = _stage1OffsetMinutes.asStateFlow()

    private val _stage2OffsetMinutes = MutableStateFlow(60)
    val stage2OffsetMinutes: StateFlow<Int> = _stage2OffsetMinutes.asStateFlow()

    private val _disclosureAcknowledged = MutableStateFlow(false)
    val disclosureAcknowledged: StateFlow<Boolean> = _disclosureAcknowledged.asStateFlow()

    private val _studentProfile = MutableStateFlow(StudentProfile())
    val studentProfile: StateFlow<StudentProfile> = _studentProfile.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val loadedTheme = try {
                ThemeMode.valueOf(
                    prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
                )
            } catch (_: Exception) {
                ThemeMode.SYSTEM
            }
            val onboardingDone = prefs.getBoolean(KEY_HAS_COMPLETED_ONBOARDING, false)
            val stage1 = prefs.getInt(KEY_STAGE1_OFFSET, 120)
            val stage2 = prefs.getInt(KEY_STAGE2_OFFSET, 60)
            val disclosure = prefs.getBoolean(KEY_DISCLOSURE_ACK, false)
            val loadedProfile = StudentProfilePrefs.load(context)

            _themeMode.value = loadedTheme
            _hasCompletedOnboarding.value = onboardingDone
            _stage1OffsetMinutes.value = stage1
            _stage2OffsetMinutes.value = stage2
            _disclosureAcknowledged.value = disclosure
            _studentProfile.value = loadedProfile
            _isInitialPrefsLoaded.value = true
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun completeOnboarding() {
        prefs.edit().putBoolean(KEY_HAS_COMPLETED_ONBOARDING, true).apply()
        _hasCompletedOnboarding.value = true
    }

    fun updateStudentProfile(
        branch: String = _studentProfile.value.branch,
        cgpa: Float? = _studentProfile.value.cgpa,
        graduationYear: Int? = _studentProfile.value.graduationYear,
        hasActiveBacklogs: Boolean = _studentProfile.value.hasActiveBacklogs
    ) {
        val updated = StudentProfile(
            branch = branch,
            cgpa = cgpa,
            graduationYear = graduationYear,
            hasActiveBacklogs = hasActiveBacklogs
        )
        StudentProfilePrefs.save(context, updated)
        _studentProfile.value = updated
    }

    fun acknowledgeDisclosure() {
        prefs.edit().putBoolean(KEY_DISCLOSURE_ACK, true).apply()
        _disclosureAcknowledged.value = true
    }

    fun setStage1Offset(minutes: Int) {
        prefs.edit().putInt(KEY_STAGE1_OFFSET, minutes).apply()
        _stage1OffsetMinutes.value = minutes
    }

    fun setStage2Offset(minutes: Int) {
        prefs.edit().putInt(KEY_STAGE2_OFFSET, minutes).apply()
        _stage2OffsetMinutes.value = minutes
    }

    fun refreshPermissions() {
        val notifGranted = checkNotificationAccessPermission()
        _notificationAccessPermitted.value = notifGranted
        _exactAlarmPermitted.value = checkExactAlarmPermission()
        _fsiPermitted.value = checkFsiPermission()
        _postNotificationsPermitted.value = checkPostNotificationsPermission()

        if (notifGranted) {
            try {
                NotificationListenerService.requestRebind(
                    ComponentName(context, EventNotificationListener::class.java)
                )
            } catch (_: Exception) {
                // Best-effort service rebind
            }
        }
    }

    private fun checkPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        const val PREFS_NAME = "eventpulse_settings"
        const val KEY_HAS_COMPLETED_ONBOARDING = "has_completed_onboarding"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_STAGE1_OFFSET = "stage1_offset"
        private const val KEY_STAGE2_OFFSET = "stage2_offset"
        private const val KEY_DISCLOSURE_ACK = "disclosure_ack"
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                pm.queryIntentActivities(launcherIntent, 0)
                    .mapNotNull { resolveInfo ->
                        val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                        val pkg = activityInfo.packageName ?: return@mapNotNull null
                        if (pkg == context.packageName) return@mapNotNull null
                        val label = resolveInfo.loadLabel(pm)?.toString()?.trim().orEmpty()
                        InstalledAppInfo(
                            packageName = pkg,
                            appName = label.ifEmpty { pkg }
                        )
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.appName.lowercase() }
            }
            _installedApps.value = apps
        }
    }

    private fun checkNotificationAccessPermission(): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    private fun checkExactAlarmPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun checkFsiPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun toggleAppMonitored(app: MonitoredAppEntity) {
        viewModelScope.launch {
            repository.setAppMonitored(app.packageName, app.appName, !app.isEnabled)
        }
    }

    fun addCustomMonitoredPackage(packageName: String, label: String) {
        val cleanedPkg = packageName.trim()
        if (cleanedPkg.isEmpty()) return
        viewModelScope.launch {
            repository.setAppMonitored(cleanedPkg, label.trim().ifEmpty { cleanedPkg }, true)
        }
    }

    fun removeMonitoredApp(packageName: String) {
        viewModelScope.launch {
            repository.removeMonitoredApp(packageName)
        }
    }

    fun scheduleThirtySecondTestDrive(): String {
        val now = System.currentTimeMillis()
        val alarmTriggerMillis = now + 30_000L
        val driveDeadlineMillis = now + 90_000L
        val eventId = "test_drive_30s_${now}"
        val realDrive = EventEntity(
            id = eventId,
            title = "Atlassian Software Engineer Drive",
            organizer = "Atlassian Campus Hiring",
            eventType = "placement",
            deadlineTimestamp = driveDeadlineMillis,
            deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(driveDeadlineMillis),
            registrationDeadlineIso = Instant.ofEpochMilli(driveDeadlineMillis).toString(),
            eventStartIso = Instant.ofEpochMilli(driveDeadlineMillis + 86_400_000L).toString(),
            venue = "Online HackerRank Assessment",
            applyUrl = "https://www.atlassian.com/company/careers/students",
            eligibility = "B.Tech CSE/IT/ECE • 7.0+ CGPA • Zero Backlogs",
            packageInfo = "₹28 LPA CTC",
            description = "Campus recruitment registration closes shortly. Complete portal application before cutoff.",
            rawSnippet = "Placement Drive Alert: Atlassian Software Engineer Drive registration closes shortly. CTC ₹28 LPA.",
            tags = "Placement,Drive,SDE,₹28 LPA",
            status = "scheduled",
            confidence = 0.99f,
            extractedVia = "placement_simulator"
        )
        viewModelScope.launch {
            repository.saveEventAndScheduleAlarms(
                event = realDrive,
                stage1Minutes = _stage1OffsetMinutes.value,
                stage2Minutes = _stage2OffsetMinutes.value
            )
            repository.scheduleCustomAlarm(
                event = realDrive,
                triggerTimestamp = alarmTriggerMillis,
                label = "FINAL DEADLINE ALERT"
            )
        }
        return DateTimeUtils.formatTime(alarmTriggerMillis)
    }

    fun simulateSampleEvent(preset: SimulatorPreset, triggerAlarmNow: Boolean = true) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val sampleDeadline = now + (2 * 60 * 60 * 1000L)
            val deadlineIso = Instant.ofEpochMilli(sampleDeadline).toString()

            val sampleEvent = when (preset) {
                SimulatorPreset.NEXACLOUD_DRIVE -> EventEntity(
                    id = UUID.randomUUID().toString(),
                    title = "NexaCloud Campus Drive 2026",
                    organizer = "NexaCloud Technologies",
                    eventType = "placement",
                    deadlineTimestamp = sampleDeadline,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(sampleDeadline),
                    registrationDeadlineIso = deadlineIso,
                    eventStartIso = Instant.ofEpochMilli(sampleDeadline + 86400000L).toString(),
                    venue = "NexaCloud Online Assessment Portal",
                    applyUrl = "https://careers.nexacloud.example",
                    eligibility = "B.Tech CSE/IT/ECE 2026 • 7.5+ CGPA • Zero Backlogs",
                    packageInfo = "₹24 LPA CTC (Base + Stocks + Sign-on)",
                    description = "Mandatory online technical assessment and aptitude cutoff.",
                    rawSnippet = "Placement Drive Alert: NexaCloud campus recruitment drive registration closes today at ${DateTimeUtils.formatTime(sampleDeadline)}. CTC 24 LPA.",
                    tags = "Placement,NexaCloud,Cloud Engineer,CTC 24 LPA",
                    status = "scheduled",
                    confidence = 0.99f,
                    extractedVia = "placement_simulator"
                )

                SimulatorPreset.PLACEMENT_DRIVE -> EventEntity(
                    id = UUID.randomUUID().toString(),
                    title = "Google Software Engineer Campus Drive 2026",
                    organizer = "Google University Recruitment",
                    eventType = "placement",
                    deadlineTimestamp = sampleDeadline,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(sampleDeadline),
                    registrationDeadlineIso = deadlineIso,
                    eventStartIso = Instant.ofEpochMilli(sampleDeadline + 86400000L).toString(),
                    venue = "Online Assessment (HackerRank Test Portal)",
                    applyUrl = "https://careers.google.com/jobs/results/",
                    eligibility = "B.Tech CSE/IT/ECE 2026 • 7.5+ CGPA • Zero Backlogs",
                    packageInfo = "₹32 LPA CTC (Base + RSUs + Sign-on)",
                    description = "Mandatory online coding assessment and aptitude cutoff.",
                    rawSnippet = "Placement Drive Alert: Google campus recruitment drive registration closes strictly TODAY at ${DateTimeUtils.formatTime(sampleDeadline)}. CTC 32 LPA.",
                    tags = "Placement,Google,Software Engineer,CTC 32 LPA",
                    status = "scheduled",
                    confidence = 0.99f,
                    extractedVia = "placement_simulator"
                )

                SimulatorPreset.HACKATHON -> EventEntity(
                    id = UUID.randomUUID().toString(),
                    title = "MLH Global Hack Week 2026",
                    organizer = "Major League Hacking",
                    eventType = "hackathon",
                    deadlineTimestamp = sampleDeadline,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(sampleDeadline),
                    registrationDeadlineIso = deadlineIso,
                    eventStartIso = Instant.ofEpochMilli(sampleDeadline + 86400000L).toString(),
                    venue = "Discord / Online",
                    applyUrl = "https://globalhackweek.mlh.io",
                    eligibility = "All students worldwide",
                    packageInfo = "$5,000 Prize Pool + Swag Kits",
                    description = "Week-long beginner-friendly hacker festival featuring daily challenges and workshops.",
                    rawSnippet = "MLH Global Hack Week registration deadline today at ${DateTimeUtils.formatTime(sampleDeadline)}! Sign up at globalhackweek.mlh.io.",
                    tags = "Hackathon,AI/ML,Web Dev",
                    status = "scheduled",
                    confidence = 0.99f,
                    extractedVia = "simulator"
                )

                SimulatorPreset.WORKSHOP -> EventEntity(
                    id = UUID.randomUUID().toString(),
                    title = "AWS Cloud & GenAI Hands-on Workshop",
                    organizer = "Amazon Web Services Student Community",
                    eventType = "workshop",
                    deadlineTimestamp = sampleDeadline,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(sampleDeadline),
                    registrationDeadlineIso = deadlineIso,
                    eventStartIso = Instant.ofEpochMilli(sampleDeadline + 172800000L).toString(),
                    venue = "Online Lab via AWS Chime",
                    applyUrl = "https://aws.amazon.com/developer/community/students",
                    eligibility = "Undergraduate & Graduate students",
                    packageInfo = "$100 Free AWS Cloud Credits",
                    description = "Learn how to build and deploy generative AI apps on AWS Bedrock.",
                    rawSnippet = "AWS Cloud & GenAI student workshop deadline today ${DateTimeUtils.formatTime(sampleDeadline)}. RSVP at aws.amazon.com/students.",
                    tags = "Workshop,Cloud,AI/ML",
                    status = "scheduled",
                    confidence = 0.98f,
                    extractedVia = "simulator"
                )

                SimulatorPreset.CODING_CONTEST -> EventEntity(
                    id = UUID.randomUUID().toString(),
                    title = "Codeforces Round #980 (Div. 2)",
                    organizer = "Codeforces",
                    eventType = "contest",
                    deadlineTimestamp = sampleDeadline,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(sampleDeadline),
                    registrationDeadlineIso = deadlineIso,
                    eventStartIso = deadlineIso,
                    venue = "Codeforces Online Platform",
                    applyUrl = "https://codeforces.com/contests",
                    eligibility = "Open to all Division 2 competitors",
                    packageInfo = "Rating changes + Certificate",
                    description = "2-hour rated contest with 6 algorithmic problem statements.",
                    rawSnippet = "Reminder: Registration closes 10 minutes before Codeforces Round #980 begins tonight.",
                    tags = "Contest,Competitive Programming,Algorithms",
                    status = "scheduled",
                    confidence = 0.97f,
                    extractedVia = "simulator"
                )

                SimulatorPreset.CAREER_FAIR -> EventEntity(
                    id = UUID.randomUUID().toString(),
                    title = "TechCrunch Global Student Career Fair 2027",
                    organizer = "TechCrunch Talent Network",
                    eventType = "career_fair",
                    deadlineTimestamp = sampleDeadline,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(sampleDeadline),
                    registrationDeadlineIso = deadlineIso,
                    eventStartIso = Instant.ofEpochMilli(sampleDeadline + 259200000L).toString(),
                    venue = "Virtual Booths & Hopin",
                    applyUrl = "https://techcrunch.com/events",
                    eligibility = "Pre-final and final year CS / IT students",
                    packageInfo = "Full-time & Summer 2027 Internships",
                    description = "Meet recruiters and founders from top tech companies and startups.",
                    rawSnippet = "Submit your resume for early interview slots at TechCrunch Career Fair.",
                    tags = "Career Fair,Placement,Startup",
                    status = "scheduled",
                    confidence = 0.96f,
                    extractedVia = "simulator"
                )
            }

            repository.saveEventAndScheduleAlarms(
                sampleEvent,
                stage1Minutes = _stage1OffsetMinutes.value,
                stage2Minutes = _stage2OffsetMinutes.value
            )

            if (triggerAlarmNow) {
                val testIntent = Intent(context, AlarmReceiver::class.java).apply {
                    putExtra("EVENT_ID", sampleEvent.id)
                    putExtra("EVENT_TITLE", sampleEvent.title)
                    putExtra("DEADLINE_FORMATTED", sampleEvent.deadlineFormatted)
                    putExtra("PACKAGE_INFO", sampleEvent.packageInfo ?: "")
                    putExtra("RAW_TEXT", sampleEvent.description ?: "")
                    putExtra("ALARM_STAGE", 1)
                    putExtra("STAGE_TITLE", "TEST SIMULATION ALARM")
                    putExtra("APPLY_URL", sampleEvent.applyUrl ?: "")
                }
                context.sendBroadcast(testIntent)
            }
        }
    }

    private val _backupStatus = MutableStateFlow<Pair<Boolean, String>?>(null)
    val backupStatus: StateFlow<Pair<Boolean, String>?> = _backupStatus.asStateFlow()

    fun clearBackupStatus() {
        _backupStatus.value = null
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val json = repository.exportBackupJson()
                    val outputStream = context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Could not open destination file")
                    outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.write(json)
                    }
                    "Backup exported successfully"
                }
            }
            _backupStatus.value = outcome.fold(
                onSuccess = { true to it },
                onFailure = { false to "Export failed: ${it.localizedMessage ?: "Unknown error"}" }
            )
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val inputStream = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not read selected file")
                    val rawJson = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    repository.importBackupJson(
                        rawJson = rawJson,
                        stage1Minutes = _stage1OffsetMinutes.value,
                        stage2Minutes = _stage2OffsetMinutes.value
                    )
                }
            }
            outcome.onSuccess { summary ->
                _studentProfile.value = StudentProfilePrefs.load(context)
                val details = buildList {
                    add("${summary.eventsRestored} deadline(s)")
                    if (summary.monitoredAppsRestored > 0) add("${summary.monitoredAppsRestored} app(s)")
                    if (summary.profileRestored) add("profile")
                }.joinToString(", ")
                _backupStatus.value = true to "Restored $details"
            }.onFailure { err ->
                _backupStatus.value = false to "Import failed: ${err.localizedMessage ?: "Invalid backup JSON"}"
            }
        }
    }
}
