package com.naomi.assistant

import android.Manifest
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.text.format.DateUtils
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.atan2
import kotlin.math.hypot
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.animation.core.Animatable

/**
 * VECTOR — voice assistant UI.
 *
 * Flow: wake word / tap -> listen (SpeechRecognizer) -> AssistantBrain (offline router,
 * on-device Gemma, or Gemini) -> speak the reply (TextToSpeech).
 *
 * The UI is a small four-screen app driven by [screen]:
 *   HOME     — the orb, live status and the conversation transcript.
 *   FACTS    — the things VECTOR remembers, as editable cards.
 *   ADD_FACT — a dedicated page to add one fact (typed or spoken).
 *   SETTINGS — voice options + one-tap links to the OS permissions VECTOR needs.
 */
class MainActivity : ComponentActivity() {

    /** What VECTOR is doing right now — drives the animated orb. */
    enum class Mood { IDLE, LISTENING, THINKING, SPEAKING }

    /** The visible page. Everything but HOME has a back arrow. */
    enum class Screen { HOME, CHAT, FACTS, ADD_FACT, SETTINGS }

    private lateinit var voice: VoiceInput
    private lateinit var speaker: Speaker
    private lateinit var brain: AssistantBrain

    private var status by mutableStateOf("Tap the orb or say \"VECTOR\"")
    private var transcript by mutableStateOf("")
    private var chatTranscript by mutableStateOf("")
    private var wakeEnabled by mutableStateOf(false)
    private var showSplash by mutableStateOf(false) // set in onCreate based on launch type
    private var voiceTrained by mutableStateOf(false)
    private var mood by mutableStateOf(Mood.IDLE)
    private var smartMode by mutableStateOf(false)
    private var factMode by mutableStateOf(false)
    private var turnJob: Job? = null
    private var chatJob: Job? = null // the in-flight assistant turn, so we can cancel on reset

    // Power button (screen off) mid-interaction → stop everything and reset to idle.
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && isInteracting()) resetToInitial()
        }
    }

    private var screen by mutableStateOf(Screen.HOME)
    private var facts by mutableStateOf<Map<String, String>>(emptyMap())
    private var setup by mutableStateOf(SetupStatus())

    // Voice-match tuning (persisted): the ECAPA similarity threshold + the last observed score.
    private var voiceThreshold by mutableStateOf(WakeService.DEFAULT_SIMILARITY_THRESHOLD)
    private var lastSim by mutableStateOf(-1f)
    private var lastSimAt by mutableStateOf(0L)

    private val enrollment by lazy { VoiceEnrollment(this) }

    /** Blocks orb taps while VECTOR is speaking the post-recording confirmation. */
    @Volatile private var recordingCooldown = false

    /** Guards a follow-up so only the first answer (barge-in OR after-question) is processed. */
    private val answerConsumed = java.util.concurrent.atomic.AtomicBoolean(true)

    private val neededPermissions = arrayOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CALENDAR,
        Manifest.permission.SEND_SMS,
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.BLUETOOTH_CONNECT
    )

    /** Action to run once the "turn on location" dialog closes (e.g. open Uber). */
    private var pendingAfterLocation: (() -> Unit)? = null

    /** Receives the result of the one-tap "turn on location" system dialog. */

    private var selectedImageBase64 by mutableStateOf<String?>(null)

    private val galleryImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) lifecycleScope.launch {
                status = "Loading image…"
                val encoded = withContext(Dispatchers.IO) {
                    try {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, bounds)
                        }
                        var sample = 1
                        while (bounds.outWidth / sample > 1600 ||
                               bounds.outHeight / sample > 1600) sample *= 2
                        val bitmap = contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(
                                it, null, BitmapFactory.Options().apply { inSampleSize = sample }
                            )
                        }
                        bitmap?.let { encodeImage(it) }
                    } catch (_: Exception) { null }
                }
                selectedImageBase64 = encoded
                status = if (encoded != null) "Image ready — ask VECTOR about it"
                         else "Could not load that image"
            }
        }

    private val vectorCameraLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val uriText = result.data?.getStringExtra(CameraActivity.RESULT_URI)
                val uri = uriText?.let { Uri.parse(it) }

                if (uri != null) lifecycleScope.launch {
                    status = "Loading captured photo…"
                    val encoded = withContext(Dispatchers.IO) {
                        try {
                            val bounds = BitmapFactory.Options().apply {
                                inJustDecodeBounds = true
                            }
                            contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it, null, bounds)
                            }
                            var sample = 1
                            while (bounds.outWidth / sample > 1600 ||
                                bounds.outHeight / sample > 1600
                            ) sample *= 2

                            val bitmap = contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(
                                    it, null,
                                    BitmapFactory.Options().apply { inSampleSize = sample }
                                )
                            }
                            bitmap?.let { encodeImage(it) }
                        } catch (_: Exception) {
                            null
                        }
                    }
                    selectedImageBase64 = encoded
                    status = if (encoded != null) {
                        "Photo saved to Gallery — ask VECTOR about it"
                    } else {
                        "Photo saved, but VECTOR couldn't load it for analysis"
                    }
                }
            }
        }

    private fun launchVectorCamera(mode: String) {
        val cameraIntent = Intent(this, CameraActivity::class.java).apply {
            putExtra(CameraActivity.EXTRA_SELFIE, mode == "selfie")
            putExtra(CameraActivity.EXTRA_AUTO_CAPTURE, mode != "preview")
        }
        vectorCameraLauncher.launch(cameraIntent)
    }

    private fun handleCameraIntent(source: Intent?) {
        val mode = source?.getStringExtra("com.naomi.assistant.VECTOR_CAMERA_REQUEST")
            ?: return
        source.removeExtra("com.naomi.assistant.VECTOR_CAMERA_REQUEST")
        launchVectorCamera(mode)
    }

    private fun encodeImage(source: Bitmap): String {
        val scale = minOf(1f, 1280f / maxOf(source.width, source.height).toFloat())
        val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true
        ) else source
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
        return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    private fun sendChatMessage(text: String) {
        val message = text.trim()
        if (message.isEmpty()) return

        chatTranscript = if (chatTranscript.isBlank()) {
            "You: $message"
        } else {
            "$chatTranscript\n\nYou: $message"
        }

        chatJob?.cancel()
        chatJob = lifecycleScope.launch {
            status = "VECTOR is thinking…"
            try {
                val answer = brain.chat(message)
                chatTranscript += "\n\nVECTOR: $answer"
                status = "Chat ready"
            } catch (e: Exception) {
                android.util.Log.e("VECTOR", "Groq chat failed", e)
                chatTranscript +=
                    "\n\nVECTOR: I couldn't connect. Please try again."
                status = "Chat connection failed"
            }
        }
    }

    private fun askAboutSelectedImage(prompt: String) {
        val image = selectedImageBase64
        if (image == null) {
            status = "Choose a photo first"
            return
        }
        turnJob = lifecycleScope.launch {
            enterMood(Mood.THINKING)
            status = "Analyzing image…"
            val question = prompt.ifBlank { "Describe this image." }
            val answer = brain.askAboutImage(question, image)
            transcript = "You: $question\n\nVECTOR: $answer"
            enterMood(Mood.SPEAKING)
            status = "Speaking…"
            speaker.speak(answer) {
                enterMood(Mood.IDLE)
                status = if (wakeEnabled) "Say \"VECTOR\" anytime…"
                         else "Tap the orb or say \"VECTOR\""
                if (wakeEnabled) WakeService.resume(this@MainActivity)
                else startListening()
            }
        }
    }

    private val locationSettingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            // Proceed regardless of allow/deny — the target app will prompt again if still off.
            pendingAfterLocation?.invoke()
            pendingAfterLocation = null
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val micGranted = result[Manifest.permission.RECORD_AUDIO] == true
            status = if (micGranted) "Tap the orb or say \"VECTOR\"" else "Microphone permission is required"
            refreshSetup()
        }

    /** Keep the screen awake while a conversation turn is in progress. */
    private fun enterMood(m: Mood) {
        mood = m
        if (m == Mood.IDLE) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show VECTOR ON TOP of the lock screen and turn the display on when woken.
        // No requestDismissKeyguard — that pushes the PIN screen in front instead.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        voice = VoiceInput(this)
        // When the user starts talking (e.g. answering a follow-up), cut VECTOR off immediately.
        voice.onSpeechStart = { speaker.stop() }
        speaker = Speaker(this)

        // A bare follow-up answer heard over VECTOR's question (via the AEC wake mic).
        WakeService.answerCallback = { word -> onSpokenAnswer(word) }
        // BuildConfig.GEMINI_API_KEY comes from local.properties (see README).
        brain = AssistantBrain(this, BuildConfig.GEMINI_API_KEY, BuildConfig.GROQ_API_KEY)
        facts = brain.memory.all()

        // Ask for everything VECTOR needs up front (mic to listen, contacts + phone to call).
        val missing = neededPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())

        voiceTrained = enrollment.isEnrolled

        // Show the splash only when the user taps the launcher icon, not on voice wake.
        showSplash = !intent.getBooleanExtra(WakeService.EXTRA_WAKE, false)

        // Restore the smart-mode (cloud) preference and apply it to the brain.
        val prefs = getSharedPreferences("naomi", MODE_PRIVATE)
        smartMode = prefs.getBoolean("smart", true)
        brain.smartMode = smartMode

        // Restore the tuned voice-match threshold and hand it to the wake service.
        voiceThreshold = prefs.getFloat("sim_threshold", WakeService.DEFAULT_SIMILARITY_THRESHOLD)
        WakeService.similarityThreshold = voiceThreshold
        lastSim = prefs.getFloat("last_similarity", -1f)
        lastSimAt = prefs.getLong("last_similarity_at", 0L)

        // Restore the "Hey VECTOR" setting: if it was on (and mic granted), re-arm listening.
        // This also covers resuming after a reboot via the BootReceiver notification.
        if (getSharedPreferences("naomi", MODE_PRIVATE).getBoolean("wake", false) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            WakeService.start(this)
            wakeEnabled = true
            status = "Say \"VECTOR\" anytime…"
        }

        // Back button: mid-interaction it means "stop and reset", not "leave the app".
        onBackPressedDispatcher.addCallback(this) {
            if (isInteracting()) {
                resetToInitial()
                return@addCallback
            }
            when (screen) {
                Screen.ADD_FACT -> screen = Screen.FACTS
                Screen.CHAT, Screen.FACTS, Screen.SETTINGS -> screen = Screen.HOME
                Screen.HOME -> {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        }

        // Catch the power button (screen off) so leaving mid-interaction resets VECTOR.
        ContextCompat.registerReceiver(
            this, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            VECTORTheme {
                Box(Modifier.fillMaxSize()) {
                    VECTORApp(
                        screen        = screen,
                        mood          = mood,
                        status        = status,
                        transcript    = transcript,
                        chatTranscript = chatTranscript,
                        onSendChat = { sendChatMessage(it) },
                        wakeEnabled   = wakeEnabled,
                        smartMode     = smartMode,
                        voiceTrained  = voiceTrained,
                        factMode      = factMode,
                        facts         = facts,
                        setup         = setup,
                        voiceThreshold = voiceThreshold,
                        lastSim       = lastSim,
                        lastSimAt     = lastSimAt,
                        onThresholdChange = { onThresholdChange(it) },
                        onNavigate    = { screen = it },
                        onOrbTap      = { onMicTapped() },
                        onWakeToggle  = { toggleWake() },
                        onSmartToggle = { onSmartToggle(it) },
                        onTrain       = { trainVoice() },
                        onVoiceFact   = { startFactMode() },
                        onSaveFact    = { key, value -> saveFact(key, value); screen = Screen.FACTS },
                        onUpdateFact  = { old, key, value -> updateFact(old, key, value) },
                        onDeleteFact  = { key -> deleteFact(key) },
                        onOpenSetup   = { openSetup(it) },
                        onPickImage = { galleryImageLauncher.launch("image/*") },
                        onTakePhoto = { launchVectorCamera("preview") },
                        onAskImage = { askAboutSelectedImage(it) },
                        hasImage = selectedImageBase64 != null,
                    )
                    // Splash overlay — shown on normal launcher open, skipped on voice wake.
                    if (showSplash) {
                        VECTORSplash(onComplete = { showSplash = false })
                    }
                }
            }
        }

        handleCameraIntent(intent)
        handleWakeIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        isForeground = true
    }

    override fun onResume() {
        super.onResume()
        // Coming back from a system settings screen — refresh the setup checklist + facts.
        refreshSetup()
        facts = brain.memory.all()
        // Freshest voice-match score (WakeService writes it live in this same process).
        if (WakeService.lastSimilarity >= 0f) {
            lastSim = WakeService.lastSimilarity
            lastSimAt = WakeService.lastSimilarityAt
        } else {
            val prefs = getSharedPreferences("naomi", MODE_PRIVATE)
            lastSim = prefs.getFloat("last_similarity", -1f)
            lastSimAt = prefs.getLong("last_similarity_at", 0L)
        }
    }

    /** Persist and apply a new voice-match threshold from the Settings slider. */
    private fun onThresholdChange(value: Float) {
        val v = value.coerceIn(0.30f, 0.90f)
        voiceThreshold = v
        WakeService.similarityThreshold = v
        getSharedPreferences("naomi", MODE_PRIVATE).edit().putFloat("sim_threshold", v).apply()
    }

    override fun onStop() {
        super.onStop()
        // Off the UI now: next "VECTOR" comes from lock/background, so verify the voice again.
        isForeground = false
    }

    /** Home or Recents — the user deliberately left. Stop everything and reset to idle.
     *  Note: this fires ONLY for a user-initiated leave, NOT when VECTOR launches a target app
     *  (dialer, Spotify, etc.), so confirmation speech for those isn't cut off. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isInteracting()) resetToInitial()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCameraIntent(intent)
        handleWakeIntent(intent)
    }

    /** If the wake service launched us (or we were woken mid-speech), start a command turn. */
    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(WakeService.EXTRA_WAKE, false) != true) return
        intent.removeExtra(WakeService.EXTRA_WAKE)
        screen = Screen.HOME // voice wake always lands on the orb
        speaker.stop() // barge-in: cut off whatever VECTOR was saying
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        }
    }

    // ── Facts ──────────────────────────────────────────────────────────────────

    private fun saveFact(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        brain.memory.put(key, value)
        facts = brain.memory.all()
    }

    private fun updateFact(oldKey: String, key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        brain.memory.update(oldKey, key, value)
        facts = brain.memory.all()
    }

    private fun deleteFact(key: String) {
        brain.memory.remove(key)
        facts = brain.memory.all()
    }

    // ── System setup deep-links ──────────────────────────────────────────────────

    /** Snapshot of which OS-level permissions/access VECTOR currently has. */
    data class SetupStatus(
        val mic: Boolean = false,
        val accessibility: Boolean = false,
        val battery: Boolean = false,
        val overlay: Boolean = false,
        val notifications: Boolean = false,
    )

    /** Which setup item a "Set up" button targets. */
    enum class Setup { MIC, ACCESSIBILITY, BATTERY, OVERLAY, NOTIFICATIONS, ALL_PERMISSIONS, ASSISTANT }

    private fun refreshSetup() {
        val pm = getSystemService(PowerManager::class.java)
        setup = SetupStatus(
            mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED,
            accessibility = isAccessibilityEnabled(),
            battery = pm?.isIgnoringBatteryOptimizations(packageName) ?: false,
            overlay = Settings.canDrawOverlays(this),
            notifications = NotificationManagerCompat.from(this).areNotificationsEnabled(),
        )
    }

    private fun isAccessibilityEnabled(): Boolean {
        if (WhatsAppSender.isEnabled) return true
        val flat = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return flat.split(':').any { it.contains(packageName, ignoreCase = true) }
    }

    /** Opens the relevant system screen so the user can grant one piece of access. */
    private fun openSetup(which: Setup) {
        val appUri = Uri.parse("package:$packageName")
        val intent = when (which) {
            Setup.MIC -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    permissionLauncher.launch(neededPermissions)
                    return
                }
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri)
            }
            // Handled entirely by openAccessibility() with its own fallback chain (which never
            // lands on the app-info page), so we return before the generic launcher below.
            Setup.ACCESSIBILITY -> { openAccessibility(); return }
            Setup.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appUri)
            Setup.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appUri)
            Setup.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            Setup.ALL_PERMISSIONS -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri)
            Setup.ASSISTANT -> Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
        }
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            // Fall back to the app's own settings page if the specific screen is unavailable.
            try {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {}
        }
    }

    /**
     * Opens the accessibility settings, preferring VECTOR's own service page.
     * Cascades so a normal app can always get *somewhere* useful:
     *   1. The service's detail page (stock Android 11+ only — some OEMs block this for apps).
     *   2. The accessibility list, scrolled/highlighted to VECTOR.
     *   3. The plain accessibility list.
     * Never falls through to the app-info page.
     */
    private fun openAccessibility() {
        val component = ComponentName(this, WhatsAppSender::class.java).flattenToString()
        val args = Bundle().apply { putString(":settings:fragment_args_key", component) }

        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(
                    Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                        .putExtra(":settings:fragment_args_key", component)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            } catch (_: Exception) {}
        }
        try {
            startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .putExtra(":settings:fragment_args_key", component)
                    .putExtra(":settings:show_fragment_args", args)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        } catch (_: Exception) {}
        try {
            startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }

    private fun toggleWake() {
        val prefs = getSharedPreferences("naomi", MODE_PRIVATE)
        if (wakeEnabled) {
            WakeService.stop(this)
            wakeEnabled = false
            status = "Tap the orb or say \"VECTOR\""
            prefs.edit().putBoolean("wake", false).apply()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(neededPermissions)
            return
        }
        WakeService.start(this)
        wakeEnabled = true
        status = "Say \"VECTOR\" anytime…"
        // Remember the choice so BootReceiver re-arms listening after a reboot.
        prefs.edit().putBoolean("wake", true).apply()
        // Ask to be exempt from battery optimization so the OS doesn't freeze the wake service.
        requestBatteryExemption()
    }

    /** Prompts to exclude VECTOR from battery optimization (Doze freezes the wake mic otherwise). */
    private fun requestBatteryExemption() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        if (pm.isIgnoringBatteryOptimizations(packageName)) return
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun onSmartToggle(on: Boolean) {
        smartMode = on
        brain.smartMode = on
        getSharedPreferences("naomi", MODE_PRIVATE).edit().putBoolean("smart", on).apply()
        status = if (on) "Smart mode on — cloud for hard questions" else "On-device only"
    }

    private fun isTurnOnLocation(lower: String): Boolean =
        Regex("\\b(location|gps)\\b").containsMatchIn(lower) &&
            Regex("\\b(on|enable|turn|start)\\b").containsMatchIn(lower)

    private fun needsLocation(lower: String): Boolean =
        Regex("\\b(uber|ola|rapido|cab|ride|taxi|swiggy|zomato|navigate|directions|near me)\\b")
            .containsMatchIn(lower) || lower.contains("take me to") || lower.contains("order food")

    /**
     * Ensures location is on, then runs [onReady]. If it's already on, [onReady] runs
     * immediately; if off, the one-tap system dialog shows and [onReady] runs once it closes —
     * so the caller can open the target app (Uber/Maps) AFTER the user enables location.
     */
    private fun ensureLocationOn(onReady: () -> Unit = {}) {
        val request = LocationSettingsRequest.Builder()
            .addLocationRequest(
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 10_000L).build()
            ).build()
        LocationServices.getSettingsClient(this)
            .checkLocationSettings(request)
            .addOnSuccessListener { onReady() } // already on → proceed straight away
            .addOnFailureListener { e ->
                if (e is ResolvableApiException) {
                    pendingAfterLocation = onReady
                    try {
                        locationSettingsLauncher.launch(IntentSenderRequest.Builder(e.resolution).build())
                    } catch (_: Exception) {
                        pendingAfterLocation = null
                        onReady()
                    }
                } else {
                    onReady() // can't resolve here → just proceed
                }
            }
    }

    /** A screen-control command: tap a labelled element, scroll, or type into a field. */
    private data class ScreenCmd(val action: String, val target: String)

    /** Recognizes "place order / tap X / select X / scroll down / type X" style commands. */
    private fun parseScreenControl(lower: String): ScreenCmd? = when {
        Regex("\\bscroll\\b").containsMatchIn(lower) ->
            ScreenCmd("scroll", if (lower.contains("up")) "up" else "down")
        Regex("\\b(place (the )?order|place it|check ?out|confirm (the )?order|proceed)\\b").containsMatchIn(lower) ->
            ScreenCmd("tap", "place order|checkout|check out|proceed|confirm|place")
        Regex("\\b(tap|click|press|select|choose)\\b").containsMatchIn(lower) -> {
            val t = firstAfterVerb(lower, "tap", "click", "press", "select", "choose")
            if (t.isBlank()) null else ScreenCmd("tap", t)
        }
        lower.startsWith("type ") -> ScreenCmd("type", lower.removePrefix("type ").trim())
        else -> null
    }

    private fun firstAfterVerb(text: String, vararg verbs: String): String {
        for (v in verbs) {
            val m = Regex("\\b$v\\b\\s+(?:on |the )?(.+)").find(text)
            if (m != null) return m.groupValues[1]
                .replace(Regex("\\b(button|option|please|now)\\b"), "").trim()
        }
        return ""
    }

    /** Sends VECTOR to the background to reveal the target app, then performs the screen action. */
    private fun performScreenControl(sc: ScreenCmd) {
        if (!WhatsAppSender.isEnabled) {
            enterMood(Mood.SPEAKING)
            status = "Enable VECTOR in Accessibility to control apps."
            speaker.speak("To control apps, please enable VECTOR in your accessibility settings.") {
                enterMood(Mood.IDLE)
            }
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
            if (wakeEnabled) WakeService.resume(this)
            return
        }
        enterMood(Mood.IDLE)
        status = "On it…"
        if (wakeEnabled) WakeService.resume(this)
        // Reveal the app that was open behind VECTOR, then act on it once it's settled.
        moveTaskToBack(true)
        Handler(Looper.getMainLooper()).postDelayed({
            WhatsAppSender.perform(sc.action, sc.target)
        }, 750)
    }

    private fun onMicTapped() {
        // If we're mid-recording, the orb tap means "stop".
        if (VoiceRecorder.isRecording) {
            stopRecordingNow()
            return
        }
        // Ignore taps while speaking the post-recording confirmation.
        if (recordingCooldown) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        speaker.stop() // tapping also interrupts any ongoing speech
        startListening()
    }

    private fun stopRecordingNow() {
        val msg = VoiceRecorder.stop()
        transcript = "VECTOR: $msg"
        enterMood(Mood.SPEAKING)
        recordingCooldown = true
        status = if (wakeEnabled) "Say \"VECTOR\" anytime…" else "Tap the orb or say \"VECTOR\""
        speaker.speak(msg) {
            recordingCooldown = false
            enterMood(Mood.IDLE)
            if (wakeEnabled) WakeService.resume(this@MainActivity)
        }
    }

    private fun startListening() {
        if (wakeEnabled) WakeService.pause(this) // free the mic from Vosk for this turn
        enterMood(Mood.LISTENING)
        status = "Listening…"
        voice.listen(
            onResult = { spoken ->
                android.util.Log.d("VECTOR", "Heard: \"$spoken\"")
                transcript = "You: $spoken"
                val lower = spoken.lowercase()
                if (isTurnOnLocation(lower)) {
                    // Pure "turn on location" — no app to redirect to, just enable it.
                    ensureLocationOn()
                    enterMood(Mood.SPEAKING)
                    status = "Turning on location…"
                    speaker.speak("Turning on location.") { enterMood(Mood.IDLE) }
                    if (wakeEnabled) WakeService.resume(this@MainActivity)
                    return@listen
                }
                route(spoken, lower)
            },
            onError = { message ->
                android.util.Log.e("VECTOR", "STT error: $message")
                enterMood(Mood.IDLE)
                status = message
                if (wakeEnabled) WakeService.resume(this@MainActivity)
            }
        )
    }

    /**
     * Asks a follow-up question and listens for the answer two ways at once:
     *  - DURING the question, the AEC wake mic listens for a bare answer ("yes/cancel/whatsapp…"),
     *    so the user can talk over VECTOR with no wake word and without it self-triggering.
     *  - If they stay silent, the normal recognizer opens the moment she finishes.
     * Whichever fires first wins (guarded by [answerConsumed]).
     */
    private fun askFollowUp(text: String) {
        answerConsumed.set(false)
        enterMood(Mood.SPEAKING)
        status = "Listening after I speak…"
        // AEC answer mode catches barge-in ("yes/whatsapp/cancel") WHILE VECTOR is speaking.
        WakeService.listenForAnswer(this)
        speaker.speak(text) {
            // ALWAYS open the full recognizer after the question — even if AEC fired on noise.
            // If the pending follow-up was already handled via barge-in, brain.hasPending is false
            // and startListening() won't try to process a stale answer.
            WakeService.pause(this)
            lifecycleScope.launch {
                delay(80)
                if (brain.hasPending) startListening()
            }
        }
    }

    /** A follow-up answer was spoken over the question (caught by the AEC wake mic). */
    private fun onSpokenAnswer(word: String) {
        if (!answerConsumed.compareAndSet(false, true)) return
        speaker.stop()
        WakeService.pause(this)
        runTurn(word)
    }

    /** Routes a recognized command to screen-control, location-gated, or a normal turn. */
    private fun route(spoken: String, lower: String) {
        val screenCmd = parseScreenControl(lower)
        if (screenCmd != null) {
            performScreenControl(screenCmd)
            return
        }
        if (needsLocation(lower)) ensureLocationOn { runTurn(spoken) } else runTurn(spoken)
    }

    /** Runs one assistant turn: think → act/answer → speak, re-arming wake afterward. */
    private fun runTurn(spoken: String) {
        enterMood(Mood.THINKING)
        status = "Thinking…"
        turnJob = lifecycleScope.launch {
            val reply = brain.handle(spoken)
            android.util.Log.d("VECTOR", "Reply: \"${reply.text}\" (listenAgain=${reply.listenAgain})")
            transcript = "You: $spoken\n\nVECTOR: ${reply.text}"
            if (reply.listenAgain) {
                askFollowUp(reply.text)
            } else {
                enterMood(Mood.SPEAKING)
                // The microphone belongs to MediaRecorder while recording.
                val canListenAgain = !VoiceRecorder.isRecording
                status = when {
                    !canListenAgain -> "Recording… tap the orb to stop"
                    wakeEnabled -> "Say \"VECTOR\" anytime…"
                    else -> "Listening for your next question…"
                }
                speaker.speak(reply.text) {
                    if (canListenAgain && !isFinishing) {
                        if (wakeEnabled) {
                            enterMood(Mood.IDLE)
                            WakeService.resume(this@MainActivity)
                        } else {
                            startListening()
                        }
                    } else {
                        enterMood(Mood.IDLE)
                    }
                }
            }
        }
    }

    /** True when VECTOR is actively doing something the user might want to abort. */
    private fun isInteracting(): Boolean =
        factMode || brain.hasPending ||
        mood == Mood.LISTENING || mood == Mood.THINKING || mood == Mood.SPEAKING

    /**
     * Hard stop: abort whatever VECTOR is doing (speaking, listening, thinking, a pending
     * follow-up, fact entry) and return to the idle home state. Triggered by Back, Home/Recents,
     * and the power button (screen off) so leaving mid-interaction always cleanly resets.
     */
    private fun resetToInitial() {
        turnJob?.cancel(); turnJob = null
        speaker.stop()
        voice.cancel()
        answerConsumed.set(true)
        factMode = false
        brain.cancel()
        enterMood(Mood.IDLE)
        transcript = ""
        screen = Screen.HOME
        if (wakeEnabled && !VoiceRecorder.isRecording) {
            WakeService.resume(this)            // back to passive "VECTOR" listening
            status = "Say \"VECTOR\" anytime…"
        } else {
            WakeService.pause(this)
            status = if (VoiceRecorder.isRecording) "Recording… tap the orb to stop"
                     else "Tap the orb or say \"VECTOR\""
        }
    }

    /**
     * One-shot fact-entry mode: listen once, try to parse a fact statement, store it.
     * Example: "my mom is Amma" → stores mom→Amma. Triggered from the Add Fact page.
     */
    private fun startFactMode() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        if (factMode) return // already listening
        factMode = true
        if (wakeEnabled) WakeService.pause(this)
        speaker.stop()
        enterMood(Mood.LISTENING)
        status = "Say a fact — e.g. \"my mom is Amma\""
        voice.listen(
            onResult = { spoken ->
                factMode = false
                enterMood(Mood.SPEAKING)
                val confirmation = brain.memory.learnFromSpeech(spoken)
                    ?: "Sorry, I didn't understand that as a fact. Try saying \"my mom is Amma\"."
                android.util.Log.i("VECTOR", "Fact input: \"$spoken\" → $confirmation")
                facts = brain.memory.all()
                if (facts.isNotEmpty()) screen = Screen.FACTS
                transcript = "You: $spoken\n\nVECTOR: $confirmation"
                status = if (wakeEnabled) "Say \"VECTOR\" anytime…" else "Tap the orb or say \"VECTOR\""
                speaker.speak(confirmation) { enterMood(Mood.IDLE) }
                if (wakeEnabled) WakeService.resume(this)
            },
            onError = { message ->
                factMode = false
                enterMood(Mood.IDLE)
                status = message
                if (wakeEnabled) WakeService.resume(this)
            }
        )
    }

    /** Records "VECTOR" 5 times and stores the user's voice fingerprint (ECAPA embedding). */
    private fun trainVoice() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        if (!enrollment.isModelAvailable) {
            val externalDir = getExternalFilesDir(null)?.absolutePath ?: "/sdcard/Android/data/com.naomi.assistant/files"
            transcript = "Voice model missing.\n\nRun on your PC:\nadb push wespeaker_resnet34.onnx \"$externalDir/\""
            status = "Voice model not found — see instructions"
            speaker.speak("The voice model file is missing. Check the instructions on screen.")
            return
        }
        screen = Screen.HOME // show the orb during the guided enrollment
        val resumeWake = wakeEnabled
        if (resumeWake) WakeService.pause(this) // free the mic for enrollment

        lifecycleScope.launch {
            val samples = ArrayList<ShortArray>()
            repeat(5) { i ->
                enterMood(Mood.SPEAKING)
                status = "Say \"VECTOR\" now (${i + 1}/5)"
                speaker.speak("Say VECTOR")
                delay(1300) // let the prompt finish + you start speaking
                enterMood(Mood.LISTENING)
                status = "Listening… (${i + 1}/5)"
                val s = withContext(Dispatchers.Default) { recordSample(1500) }
                samples.add(s)
                delay(400)
            }
            enterMood(Mood.THINKING)
            status = "Saving your voice…"
            withContext(Dispatchers.Default) { enrollment.enroll(samples) }
            voiceTrained = enrollment.isEnrolled
            enterMood(Mood.IDLE)
            status = if (voiceTrained) "Voice trained ✓ — say \"VECTOR\"" else "Training failed, try again"
            if (resumeWake) WakeService.resume(this@MainActivity)
        }
    }

    @Suppress("MissingPermission")
    private fun recordSample(ms: Int): ShortArray {
        val sr = 16000
        val min = AudioRecord.getMinBufferSize(
            sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, sr,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, sr)
        )
        val total = sr * ms / 1000
        val out = ShortArray(total)
        return try {
            rec.startRecording()
            var off = 0
            while (off < total) {
                val n = rec.read(out, off, total - off)
                if (n <= 0) break
                off += n
            }
            if (off == total) out else out.copyOf(off)
        } finally {
            try { rec.stop() } catch (e: Exception) {}
            rec.release()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        voice.destroy()
        speaker.shutdown()
        super.onDestroy()
    }

    companion object {
        /** True while the activity is on screen — WakeService skips voice verification then. */
        @Volatile
        var isForeground = false
    }
}

// ── Design Tokens ────────────────────────────────────────────────────────────
private val BgColor          = Color(0xFF0F131F)
private val PrimaryViolet    = Color(0xFFC6BFFF)
private val CyanAccent       = Color(0xFF00D9FF)
private val MagentaAccent    = Color(0xFFDE4DFF)
private val RecordingRed     = Color(0xFFFF4444)
private val SuccessGreen     = Color(0xFF3DD68C)
private val SurfaceHigh      = Color(0xFF262A37)
private val OnSurface        = Color(0xFFDFE2F3)
private val OnSurfaceVariant = Color(0xFFC8C4D7)
private val OutlineColor     = Color(0xFF928EA0)

private val GlassFill   = Color.White.copy(alpha = 0.08f)
private val GlassBorder = Color.White.copy(alpha = 0.12f)

// ── Fonts ─────────────────────────────────────────────────────────────────────
private val fontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage   = "com.google.android.gms",
    certificates      = R.array.com_google_android_gms_fonts_certs
)
private val SpaceGrotesk = FontFamily(
    Font(GoogleFont("Space Grotesk"), fontProvider, FontWeight.Medium),
    Font(GoogleFont("Space Grotesk"), fontProvider, FontWeight.SemiBold),
    Font(GoogleFont("Space Grotesk"), fontProvider, FontWeight.Bold),
)
private val InterFamily = FontFamily(
    Font(GoogleFont("Inter"), fontProvider, FontWeight.Normal),
    Font(GoogleFont("Inter"), fontProvider, FontWeight.Medium),
)

// ── Theme wrapper ─────────────────────────────────────────────────────────────
@Composable
private fun VECTORTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}

// ── App shell: routes between the four screens ─────────────────────────────────
@Composable
private fun VECTORApp(
    screen: MainActivity.Screen,
    mood: MainActivity.Mood,
    status: String,
    transcript: String,
    chatTranscript: String,
    onSendChat: (String) -> Unit,
    wakeEnabled: Boolean,
    smartMode: Boolean,
    voiceTrained: Boolean,
    factMode: Boolean,
    facts: Map<String, String>,
    setup: MainActivity.SetupStatus,
    voiceThreshold: Float,
    lastSim: Float,
    lastSimAt: Long,
    onThresholdChange: (Float) -> Unit,
    onNavigate: (MainActivity.Screen) -> Unit,
    onOrbTap: () -> Unit,
    onWakeToggle: () -> Unit,
    onSmartToggle: (Boolean) -> Unit,
    onTrain: () -> Unit,
    onVoiceFact: () -> Unit,
    onSaveFact: (String, String) -> Unit,
    onUpdateFact: (String, String, String) -> Unit,
    onDeleteFact: (String) -> Unit,
    onOpenSetup: (MainActivity.Setup) -> Unit,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onAskImage: (String) -> Unit,
    hasImage: Boolean,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(BgColor)
    ) {
        AmbientBackground()

        AnimatedContent(
            targetState = screen,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            label = "screen"
        ) { current ->
            when (current) {
                MainActivity.Screen.HOME -> HomeScreen(
                    mood = mood, status = status, transcript = transcript,
                    factCount = facts.size,
                    onOrbTap = onOrbTap,
                    onNavigate = onNavigate,
                    onPickImage = onPickImage,
                    onTakePhoto = onTakePhoto,
                    onAskImage = onAskImage,
                    hasImage = hasImage
                )
                MainActivity.Screen.CHAT -> ChatScreen(
                    transcript = chatTranscript,
                    onSend = onSendChat,
                    onNavigate = onNavigate,
                )
                MainActivity.Screen.FACTS -> FactsScreen(
                    facts = facts,
                    onBack = { onNavigate(MainActivity.Screen.HOME) },
                    onAdd = { onNavigate(MainActivity.Screen.ADD_FACT) },
                    onUpdate = onUpdateFact,
                    onDelete = onDeleteFact,
                    onNavigate = onNavigate,
                )
                MainActivity.Screen.ADD_FACT -> AddFactScreen(
                    factMode = factMode,
                    onBack = { onNavigate(MainActivity.Screen.FACTS) },
                    onSave = onSaveFact,
                    onVoiceFact = onVoiceFact,
                )
                MainActivity.Screen.SETTINGS -> SettingsScreen(
                    wakeEnabled = wakeEnabled,
                    smartMode = smartMode,
                    voiceTrained = voiceTrained,
                    setup = setup,
                    voiceThreshold = voiceThreshold,
                    lastSim = lastSim,
                    lastSimAt = lastSimAt,
                    onThresholdChange = onThresholdChange,
                    onBack = { onNavigate(MainActivity.Screen.HOME) },
                    onWakeToggle = onWakeToggle,
                    onSmartToggle = onSmartToggle,
                    onTrain = onTrain,
                    onOpenSetup = onOpenSetup,
                    onNavigate = onNavigate,
                )
            }
        }
    }
}

// ── Ambient gradient blobs (shared background) ─────────────────────────────────
@Composable
private fun AmbientBackground() {
    Box(
        Modifier
            .size(380.dp)
            .offset((-60).dp, (-80).dp)
            .background(
                Brush.radialGradient(listOf(PrimaryViolet.copy(alpha = 0.07f), Color.Transparent)),
                CircleShape
            )
    )
    Box(
        Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.BottomEnd
    ) {
        Box(
            Modifier
                .size(300.dp)
                .offset(60.dp, 80.dp)
                .background(
                    Brush.radialGradient(listOf(CyanAccent.copy(alpha = 0.06f), Color.Transparent)),
                    CircleShape
                )
        )
    }
}

// ── HOME ────────────────────────────────────────────────────────────────────
@Composable
private fun HomeScreen(
    mood: MainActivity.Mood,
    status: String,
    transcript: String,
    factCount: Int,
    onOrbTap: () -> Unit,
    onNavigate: (MainActivity.Screen) -> Unit,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onAskImage: (String) -> Unit,
    hasImage: Boolean,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isRecording = status.startsWith("Recording")
    var quickAsk by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF050508))
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { onNavigate(MainActivity.Screen.FACTS) },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.03f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            ) {
                Icon(Icons.Outlined.Layers, contentDescription = "Memory", tint = Color(0xFFF4F6FB), modifier = Modifier.size(18.dp))
            }

            Text(
                "VECTOR",
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                letterSpacing = 5.sp,
                color = Color(0xFFF4F6FB)
            )

            IconButton(
                onClick = { onNavigate(MainActivity.Screen.SETTINGS) },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.03f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Color(0xFFF4F6FB), modifier = Modifier.size(18.dp))
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VECTOROrb(mood = mood, isRecording = isRecording, onTap = onOrbTap)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "Hello ",
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    color = Color(0xFFF4F6FB)
                )
                Text(
                    "Buddy",
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    color = Color(0xFFA855F7)
                )
            }

            Text(
                if (status.isNotBlank()) status else "How can I help you today?",
                fontFamily = InterFamily,
                fontSize = 13.sp,
                color = Color(0xFF8B90A5),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MinimalFeatureTile(
                    title = "Ask / Search",
                    icon = Icons.Outlined.AutoAwesome,
                    accent = Color(0xFF38BDF8),
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(MainActivity.Screen.CHAT) }
                )
                MinimalFeatureTile(
                    title = "Upload Photo",
                    icon = Icons.Outlined.Layers,
                    accent = Color(0xFFA855F7),
                    modifier = Modifier.weight(1f),
                    onClick = onPickImage
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MinimalFeatureTile(
                    title = "Take Photo",
                    icon = Icons.Outlined.GraphicEq,
                    accent = Color(0xFF818CF8),
                    modifier = Modifier.weight(1f),
                    onClick = onTakePhoto
                )
                MinimalFeatureTile(
                    title = "Call Vector",
                    icon = Icons.Outlined.RecordVoiceOver,
                    accent = Color(0xFF34D399),
                    modifier = Modifier.weight(1f),
                    onClick = onOrbTap
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.03f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .clickable {
                        if (transcript.isNotBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("VECTOR", transcript))
                            android.widget.Toast.makeText(context, "Copied from chat", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            onNavigate(MainActivity.Screen.CHAT)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Outlined.Bookmark,
                    contentDescription = null,
                    tint = Color(0xFFA855F7),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (transcript.isNotBlank()) "Copy from Chat" else "Recent Chat & Copy",
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = Color(0xFFF4F6FB)
                )
            }

            if (transcript.isNotBlank()) {
                TranscriptCard(transcript = transcript)
            }

            if (hasImage) {
                OutlinedTextField(
                    value = quickAsk,
                    onValueChange = { quickAsk = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Ask about this photo...", color = Color(0xFF8B90A5)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                        focusedTextColor = Color(0xFFF4F6FB),
                        unfocusedTextColor = Color(0xFFF4F6FB)
                    )
                )
                ImageActionChip(
                    "Solve from Photo",
                    { onAskImage(quickAsk.ifBlank { "Solve this problem step by step." }) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = true
                )
            }

            Spacer(Modifier.height(6.dp))
        }

        VECTORBottomBar(
            current = MainActivity.Screen.HOME,
            factCount = factCount,
            onNavigate = onNavigate
        )
    }
}

@Composable
private fun MinimalFeatureTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .height(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(18.dp))
        Text(
            title,
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = Color(0xFFF4F6FB),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Voice Orb ─────────────────────────────────────────────────────────────────
@Composable
private fun VECTOROrb(
    mood: MainActivity.Mood,
    isRecording: Boolean,
    onTap: () -> Unit
) {
    val orbColor by animateColorAsState(
        targetValue = when {
            isRecording                          -> RecordingRed
            mood == MainActivity.Mood.LISTENING -> CyanAccent
            mood == MainActivity.Mood.THINKING  -> PrimaryViolet
            mood == MainActivity.Mood.SPEAKING  -> MagentaAccent
            else                                -> PrimaryViolet
        },
        animationSpec = tween(400),
        label = "orbColor"
    )

    val inf = rememberInfiniteTransition(label = "orb")

    // Idle / speaking / recording: gentle breathe
    val breathe by inf.animateFloat(
        initialValue = 0.95f, targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(2000, easing = EaseInOut), RepeatMode.Reverse),
        label = "breathe"
    )

    // Listening: three ring expansion values (staggered)
    val ring1 by inf.animateFloat(
        initialValue = 1f, targetValue = 2.4f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "ring1"
    )
    val ring2 by inf.animateFloat(
        initialValue = 1f, targetValue = 2.4f,
        animationSpec = infiniteRepeatable(tween(1800, delayMillis = 600, easing = LinearEasing), RepeatMode.Restart),
        label = "ring2"
    )
    val ring3 by inf.animateFloat(
        initialValue = 1f, targetValue = 2.4f,
        animationSpec = infiniteRepeatable(tween(1800, delayMillis = 1200, easing = LinearEasing), RepeatMode.Restart),
        label = "ring3"
    )

    // Thinking: spinning arc
    val arcRotation by inf.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart),
        label = "arcRot"
    )

    // Stars orbiting the orb (always active)
    val orbitAngle by inf.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit"
    )

    val orbSize = 180.dp

    Box(
        Modifier.size(300.dp),
        contentAlignment = Alignment.Center
    ) {
        // Rings (LISTENING only)
        if (mood == MainActivity.Mood.LISTENING) {
            listOf(ring1, ring2, ring3).forEach { s ->
                val alpha = (1f - (s - 1f) / 1.4f).coerceIn(0f, 0.6f)
                Box(
                    Modifier
                        .size(orbSize)
                        .scale(s)
                        .border(2.dp, CyanAccent.copy(alpha = alpha), CircleShape)
                )
            }
        }

        // Ambient glow halo
        Box(
            Modifier
                .size(orbSize + 40.dp)
                .background(
                    Brush.radialGradient(
                        listOf(orbColor.copy(alpha = 0.18f), Color.Transparent)
                    ),
                    CircleShape
                )
        )

        // Orbiting stars
        Canvas(Modifier.size(300.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val orbPx = 90.dp.toPx()
            ORBIT_STARS.forEach { star ->
                val a = (if (star.reversed) -orbitAngle + star.a0Deg
                         else orbitAngle + star.a0Deg) * DEG_TO_RAD
                val r = orbPx * star.rMult
                val x = cx + r * cos(a)
                val y = cy + r * sin(a) * star.yScale
                drawCircle(
                    color = star.tint.copy(alpha = star.alpha),
                    radius = star.dotR.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }

        // Thinking: spinning arc on canvas
        if (mood == MainActivity.Mood.THINKING) {
            Canvas(Modifier.size(orbSize + 20.dp)) {
                rotate(arcRotation) {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color.Transparent, PrimaryViolet, Color.Transparent)),
                        startAngle = 0f,
                        sweepAngle = 160f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
            }
        }

        // Core orb
        val coreScale = when (mood) {
            MainActivity.Mood.LISTENING -> 1f
            else                        -> breathe
        }
        Box(
            Modifier
                .size(orbSize)
                .scale(coreScale)
                .background(
                    Brush.radialGradient(
                        listOf(orbColor.copy(alpha = 0.9f), orbColor.copy(alpha = 0.5f))
                    ),
                    CircleShape
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.05f))
                    ),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTap
                ),
            contentAlignment = Alignment.Center
        ) {
            // Inner glass highlight
            Box(
                Modifier
                    .size(orbSize * 0.55f)
                    .offset(x = (-12).dp, y = (-16).dp)
                    .background(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.15f), Color.Transparent)),
                        CircleShape
                    )
            )
        }
    }
}

private data class OrbitStar(val angleDeg: Float, val radiusFactor: Float, val sizePx: Float, val color: androidx.compose.ui.graphics.Color, val alpha: Float)
private val ORBIT_STARS = listOf(OrbitStar(25f, 1.18f, 3.5f, androidx.compose.ui.graphics.Color(0xFF7DD3FC), 0.75f), OrbitStar(140f, 1.24f, 2.8f, androidx.compose.ui.graphics.Color(0xFFA78BFA), 0.65f), OrbitStar(265f, 1.15f, 3.2f, androidx.compose.ui.graphics.Color(0xFF38BDF8), 0.70f))

@androidx.compose.runtime.Composable fun VECTORSplash(onFinished: () -> Unit = {}) { androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(450); onFinished() } androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF050508)), contentAlignment = androidx.compose.ui.Alignment.Center) { androidx.compose.material3.Text("VECTOR AI", color = androidx.compose.ui.graphics.Color.White) } }
@androidx.compose.runtime.Composable fun ChatScreen(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, onBack: () -> Unit = {}) { androidx.compose.foundation.layout.Column(modifier = modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF050508)).padding(16.dp)) { androidx.compose.material3.Text("VECTOR Chat", color = androidx.compose.ui.graphics.Color.White) } }
@androidx.compose.runtime.Composable fun FactsScreen(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, onAddFact: () -> Unit = {}) { androidx.compose.foundation.layout.Column(modifier = modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF050508)).padding(16.dp)) { androidx.compose.material3.Text("Memory & Facts", color = androidx.compose.ui.graphics.Color.White) } }
@androidx.compose.runtime.Composable fun AddFactScreen(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, onDone: () -> Unit = {}) { androidx.compose.foundation.layout.Column(modifier = modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF050508)).padding(16.dp)) { androidx.compose.material3.Text("Add Fact", color = androidx.compose.ui.graphics.Color.White) } }
@androidx.compose.runtime.Composable fun SettingsScreen(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) { androidx.compose.foundation.layout.Column(modifier = modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF050508)).padding(16.dp)) { androidx.compose.material3.Text("Settings", color = androidx.compose.ui.graphics.Color.White) } }
@androidx.compose.runtime.Composable fun TranscriptCard(text: String = "", modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) { androidx.compose.material3.Surface(modifier = modifier.fillMaxWidth(), color = androidx.compose.ui.graphics.Color(0xFF0D0E14)) { androidx.compose.material3.Text(text.ifBlank { "Transcript ready" }, color = androidx.compose.ui.graphics.Color.White, modifier = androidx.compose.ui.Modifier.padding(14.dp)) } }
@androidx.compose.runtime.Composable fun ImageActionChip(label: String, onClick: () -> Unit, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, enabled: Boolean = true) { androidx.compose.material3.Button(onClick = onClick, enabled = enabled, modifier = modifier) { androidx.compose.material3.Text(label) } }
@androidx.compose.runtime.Composable fun VECTORBottomBar(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) { androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFF050508)).padding(8.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { androidx.compose.material3.Text("VECTOR OLED", color = androidx.compose.ui.graphics.Color(0xFF8B90A0)) } }