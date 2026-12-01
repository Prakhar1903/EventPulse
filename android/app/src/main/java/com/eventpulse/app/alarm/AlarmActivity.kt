package com.eventpulse.app.alarm

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.eventpulse.app.R
import kotlin.math.abs

class AlarmActivity : AppCompatActivity() {

    companion object {
        const val ACTION_CLOSE_ALARM_ACTIVITY = "com.eventpulse.app.ACTION_CLOSE_ALARM_ACTIVITY"
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var eventId: String = ""
    private var stage: Int = 1
    private var customAlarmId: String = ""
    private var applyUrl: String = ""
    private var isActionTriggered = false

    private val closeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val targetEventId = intent?.getStringExtra("EVENT_ID").orEmpty()
            if (targetEventId.isBlank() || targetEventId == eventId) {
                isActionTriggered = true
                stopAlarm()
                finish()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Allow showing over lockscreen and waking up display
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        setContentView(R.layout.activity_alarm)

        val rootView = findViewById<View>(R.id.layoutAlarmRoot)
        val bottomSection = findViewById<View>(R.id.layoutBottomSection)
        val scrollContent = findViewById<View>(R.id.scrollAlarmContent)
        val baseBottomPadding = bottomSection.paddingBottom
        val baseScrollTopPadding = scrollContent.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            bottomSection.setPadding(
                bottomSection.paddingLeft,
                bottomSection.paddingTop,
                bottomSection.paddingRight,
                baseBottomPadding + bars.bottom
            )
            scrollContent.setPadding(
                scrollContent.paddingLeft,
                baseScrollTopPadding + bars.top,
                scrollContent.paddingRight,
                scrollContent.paddingBottom
            )
            insets
        }

        eventId = intent.getStringExtra("EVENT_ID") ?: ""
        val eventTitle = intent.getStringExtra("EVENT_TITLE") ?: "Event Deadline"
        val deadlineFormatted = intent.getStringExtra("DEADLINE_FORMATTED") ?: ""
        val packageInfo = intent.getStringExtra("PACKAGE_INFO") ?: ""
        val rawText = intent.getStringExtra("RAW_TEXT") ?: ""
        stage = intent.getIntExtra("ALARM_STAGE", 1)
        customAlarmId = intent.getStringExtra("CUSTOM_ALARM_ID") ?: ""
        val stageTitle = intent.getStringExtra("STAGE_TITLE") ?: "DEADLINE ALARM"
        applyUrl = intent.getStringExtra("APPLY_URL") ?: ""

        val layoutAlarmHalo = findViewById<FrameLayout>(R.id.layoutAlarmHalo)
        val ivAlarmIcon = findViewById<ImageView>(R.id.ivAlarmIcon)
        val tvStageBanner = findViewById<TextView>(R.id.tvStageBanner)
        val tvCompany = findViewById<TextView>(R.id.tvCompanyName)
        val tvPackageBadge = findViewById<TextView>(R.id.tvPackageBadge)
        val tvDeadline = findViewById<TextView>(R.id.tvDeadlineInfo)
        val tvRaw = findViewById<TextView>(R.id.tvRawDescription)
        val layoutRawCard = findViewById<LinearLayout>(R.id.layoutRawCard)

        val layoutSliderContainer = findViewById<FrameLayout>(R.id.layoutSliderContainer)
        val tvSliderLeftLabel = findViewById<TextView>(R.id.tvSliderLeftLabel)
        val tvSliderRightLabel = findViewById<TextView>(R.id.tvSliderRightLabel)
        val layoutSliderThumb = findViewById<FrameLayout>(R.id.layoutSliderThumb)
        val ivThumbIcon = findViewById<ImageView>(R.id.ivThumbIcon)
        val btnOpenPortal = findViewById<View>(R.id.btnOpenPortal)

        tvCompany.text = eventTitle
        tvDeadline.text = if (deadlineFormatted.isNotBlank()) deadlineFormatted else "Deadline Pending"

        if (rawText.isNotBlank()) {
            tvRaw.text = rawText
            layoutRawCard.visibility = View.VISIBLE
        } else {
            layoutRawCard.visibility = View.GONE
        }

        if (packageInfo.isNotBlank()) {
            tvPackageBadge.text = packageInfo
            tvPackageBadge.visibility = View.VISIBLE
        } else {
            tvPackageBadge.visibility = View.GONE
        }

        tvStageBanner.text = stageTitle.uppercase()

        // Visual distinction for final hour stage
        if (stage == 2) {
            tvStageBanner.setBackgroundResource(R.drawable.bg_stage_banner_urgent)
            tvStageBanner.setTextColor(0xFFEF4444.toInt())
            layoutAlarmHalo.setBackgroundResource(R.drawable.bg_alarm_icon_halo_urgent)
            ivAlarmIcon.setImageResource(R.drawable.ic_alarm_urgent)
        }

        // Dual-direction interactive slider setup
        var dX = 0f
        var initialX = 0f
        var maxSlideDistance = 0f

        layoutSliderContainer.post {
            val containerWidth = layoutSliderContainer.width
            val thumbWidth = layoutSliderThumb.width
            val marginPx = 8f * resources.displayMetrics.density
            initialX = (containerWidth - thumbWidth) / 2f
            layoutSliderThumb.x = initialX
            maxSlideDistance = ((containerWidth - thumbWidth) / 2f - marginPx).coerceAtLeast(1f)
        }

        layoutSliderThumb.setOnTouchListener { view, event ->
            if (isActionTriggered) return@setOnTouchListener false

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dX = view.x - event.rawX
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    var newX = event.rawX + dX
                    val minX = initialX - maxSlideDistance
                    val maxX = initialX + maxSlideDistance

                    if (newX < minX) newX = minX
                    if (newX > maxX) newX = maxX

                    view.x = newX
                    val offset = newX - initialX

                    if (offset < 0) {
                        val progress = abs(offset) / maxSlideDistance
                        tvSliderLeftLabel.alpha = 1f - (progress * 0.7f)
                        tvSliderRightLabel.alpha = (1f - progress).coerceAtLeast(0.1f)
                        ivThumbIcon.rotation = -progress * 45f
                    } else {
                        val progress = offset / maxSlideDistance
                        tvSliderRightLabel.alpha = 1f - (progress * 0.7f)
                        tvSliderLeftLabel.alpha = (1f - progress).coerceAtLeast(0.1f)
                        ivThumbIcon.rotation = progress * 45f
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    val currentOffset = view.x - initialX
                    val threshold = maxSlideDistance * 0.65f

                    if (currentOffset <= -threshold) {
                        isActionTriggered = true
                        handleCancelAll()
                    } else if (currentOffset >= threshold) {
                        isActionTriggered = true
                        handleSnooze()
                    } else {
                        view.animate()
                            .x(initialX)
                            .setInterpolator(OvershootInterpolator())
                            .setDuration(220)
                            .start()
                        ivThumbIcon.animate().rotation(0f).setDuration(200).start()
                        tvSliderLeftLabel.animate().alpha(1f).setDuration(180).start()
                        tvSliderRightLabel.animate().alpha(1f).setDuration(180).start()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    view.animate()
                        .x(initialX)
                        .setInterpolator(OvershootInterpolator())
                        .setDuration(220)
                        .start()
                    ivThumbIcon.animate().rotation(0f).setDuration(200).start()
                    tvSliderLeftLabel.animate().alpha(1f).setDuration(180).start()
                    tvSliderRightLabel.animate().alpha(1f).setDuration(180).start()
                    true
                }

                else -> false
            }
        }

        // Hide portal button cleanly when no applyUrl was extracted
        if (applyUrl.isBlank()) {
            btnOpenPortal.visibility = View.GONE
        } else {
            btnOpenPortal.visibility = View.VISIBLE
            btnOpenPortal.setOnClickListener {
                stopAlarm()
                try {
                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(applyUrl))
                    startActivity(browserIntent)
                } catch (e: Exception) {
                    Toast.makeText(this, "Could not open URL: $applyUrl", Toast.LENGTH_SHORT).show()
                }
                finish()
            }
        }

        startAlarmSound()

        val filter = IntentFilter(ACTION_CLOSE_ALARM_ACTIVITY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(closeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(closeReceiver, filter)
        }
    }

    private fun handleSnooze() {
        stopAlarm()
        Toast.makeText(this, "Alarm snoozed (10 mins)", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun handleCancelAll() {
        stopAlarm()
        if (eventId.isNotEmpty()) {
            AlarmScheduler.cancelAlarm(this, eventId, customAlarmId, stage)
        }
        Toast.makeText(this, "Alarm dismissed", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun startAlarmSound() {
        try {
            var alertUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (alertUri == null) {
                alertUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }

            mediaPlayer = MediaPlayer().apply {
                setDataSource(applicationContext, alertUri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        try {
            vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            val pattern = longArrayOf(0, 800, 400, 800, 400, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopAlarm() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            mediaPlayer = null
        } catch (e: Exception) {
            e.printStackTrace()
        }

        try {
            vibrator?.cancel()
            vibrator = null
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(abs(eventId.hashCode()) % 100000)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(closeReceiver)
        } catch (_: Exception) {
        }
        stopAlarm()
    }
}
