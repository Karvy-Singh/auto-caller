package com.example.autocaller.ui

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import com.example.autocaller.R
import com.example.autocaller.calling.AutoCallController
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var numberInput: EditText
    private lateinit var attemptsInput: EditText
    private lateinit var simSelection: RadioGroup
    private lateinit var requirementsStatus: TextView
    private lateinit var callState: TextView
    private lateinit var currentNumber: TextView
    private lateinit var callTimer: TextView
    private lateinit var attemptProgress: TextView
    private lateinit var answerButton: Button
    private lateinit var muteButton: Button
    private lateinit var speakerButton: Button
    private lateinit var hangUpButton: Button
    private lateinit var stopButton: Button

    private val timerHandler = Handler(Looper.getMainLooper())
    private var latestState = AutoCallController.UiState()
    private val timerTick = object : Runnable {
        override fun run() {
            updateTimer()
            timerHandler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        numberInput = findViewById(R.id.phoneNumber)
        attemptsInput = findViewById(R.id.maximumAttempts)
        simSelection = findViewById(R.id.simSelection)
        requirementsStatus = findViewById(R.id.requirementsStatus)
        callState = findViewById(R.id.callState)
        currentNumber = findViewById(R.id.currentNumber)
        callTimer = findViewById(R.id.callTimer)
        attemptProgress = findViewById(R.id.attemptProgress)
        answerButton = findViewById(R.id.answerCall)
        muteButton = findViewById(R.id.muteCall)
        speakerButton = findViewById(R.id.speakerCall)
        hangUpButton = findViewById(R.id.hangUp)
        stopButton = findViewById(R.id.stopCalling)

        val requestedNumber = intent.data?.schemeSpecificPart
        val preferences = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
        val lastNumber = preferences.getString(KEY_LAST_NUMBER, "")
        numberInput.setText(requestedNumber ?: lastNumber)
        simSelection.check(
            if (preferences.getInt(KEY_LAST_SIM_SLOT, 0) == 1) R.id.sim2 else R.id.sim1
        )
        findViewById<Button>(R.id.startCalling).setOnClickListener { prepareAndStart() }
        stopButton.setOnClickListener { AutoCallController.stop() }
        answerButton.setOnClickListener { AutoCallController.answer() }
        muteButton.setOnClickListener { AutoCallController.toggleMute() }
        speakerButton.setOnClickListener { AutoCallController.toggleSpeaker() }
        hangUpButton.setOnClickListener { AutoCallController.hangUp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.schemeSpecificPart?.let(numberInput::setText)
    }

    override fun onResume() {
        super.onResume()
        updateRequirements()
        AutoCallController.setListener(::renderCallState)
        timerHandler.post(timerTick)
    }

    override fun onPause() {
        AutoCallController.setListener(null)
        timerHandler.removeCallbacks(timerTick)
        super.onPause()
    }

    private fun prepareAndStart() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (!roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
            requirementsStatus.text = "Default phone access required"
            startActivityForResult(
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER),
                REQUEST_DIALER_ROLE
            )
            return
        }

        val missingPermissions = REQUIRED_PERMISSIONS.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPermissions.isNotEmpty()) {
            requestPermissions(missingPermissions.toTypedArray(), REQUEST_CALL_PERMISSION)
            return
        }

        val number = numberInput.text.toString().trim()
        val attempts = attemptsInput.text.toString().toIntOrNull()
        if (number.isEmpty() || attempts == null || attempts !in 1..10) {
            Toast.makeText(this, "Enter a number and 1-10 attempts", Toast.LENGTH_SHORT).show()
            return
        }

        val telephonyManager = getSystemService(TelephonyManager::class.java)
        if (telephonyManager.isEmergencyNumber(number)) {
            Toast.makeText(this, "Emergency numbers are not allowed", Toast.LENGTH_SHORT).show()
            return
        }

        val simSlot = if (simSelection.checkedRadioButtonId == R.id.sim2) 1 else 0
        val phoneAccount = phoneAccountForSimSlot(simSlot)
        if (phoneAccount == null) {
            Toast.makeText(this, "SIM ${simSlot + 1} is not available for calls", Toast.LENGTH_LONG).show()
            return
        }

        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_NUMBER, number)
            .putInt(KEY_LAST_SIM_SLOT, simSlot)
            .apply()
        AutoCallController.start(applicationContext, number, attempts, phoneAccount)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_DIALER_ROLE) {
            if (resultCode == RESULT_OK) prepareAndStart()
            else Toast.makeText(this, "Default phone app access is required", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CALL_PERMISSION &&
            grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        ) {
            prepareAndStart()
        } else if (requestCode == REQUEST_CALL_PERMISSION) {
            Toast.makeText(this, "Phone permission is required", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateRequirements() {
        val roleManager = getSystemService(RoleManager::class.java)
        val hasRole = roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        val hasPermission = checkSelfPermission(Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        requirementsStatus.text = when {
            hasRole && hasPermission -> "Ready to place calls"
            !hasRole -> "Default phone access required"
            else -> "Phone permission required"
        }
    }

    private fun phoneAccountForSimSlot(simSlot: Int): PhoneAccountHandle? {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val telecomManager = getSystemService(TelecomManager::class.java)
        val simAccounts = telecomManager.callCapablePhoneAccounts.filter { handle ->
            telecomManager.getPhoneAccount(handle)
                ?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return simAccounts.getOrNull(simSlot)
        }

        val telephonyManager = getSystemService(TelephonyManager::class.java)
        return simAccounts.firstOrNull { handle ->
            val subscriptionId = telephonyManager.getSubscriptionId(handle)
            SubscriptionManager.getSlotIndex(subscriptionId) == simSlot
        }
    }

    private fun renderCallState(state: AutoCallController.UiState) {
        latestState = state
        currentNumber.text = state.number
        callState.text = when (state.phase) {
            AutoCallController.Phase.IDLE -> "READY"
            AutoCallController.Phase.DIALING -> "CALLING"
            AutoCallController.Phase.RINGING -> "INCOMING CALL"
            AutoCallController.Phase.CONNECTED -> "CONNECTED"
            AutoCallController.Phase.ON_HOLD -> "ON HOLD"
            AutoCallController.Phase.RETRY_WAIT -> "RETRYING IN 5 SECONDS"
            AutoCallController.Phase.ENDED -> "CALL ENDED"
            AutoCallController.Phase.STOPPED -> "RETRIES STOPPED"
        }
        attemptProgress.text = if (state.maximumAttempts > 0) {
            "Attempt ${state.currentAttempt} of ${state.maximumAttempts}"
        } else {
            "No retry sequence running"
        }

        answerButton.visibility = if (state.phase == AutoCallController.Phase.RINGING) View.VISIBLE else View.GONE
        muteButton.isEnabled = state.hasCall
        muteButton.isSelected = state.isMuted
        muteButton.alpha = if (state.hasCall) 1f else 0.45f
        speakerButton.isEnabled = state.hasCall
        speakerButton.isSelected = state.isSpeakerOn
        speakerButton.alpha = if (state.hasCall) 1f else 0.45f
        hangUpButton.isEnabled = state.hasCall
        hangUpButton.alpha = if (state.hasCall) 1f else 0.45f
        stopButton.isEnabled = state.retriesActive
        stopButton.alpha = if (state.retriesActive) 1f else 0.45f
        updateTimer()
    }

    private fun updateTimer() {
        val startedAt = latestState.connectedAt
        if (startedAt == null) {
            callTimer.text = "00:00"
            return
        }

        val finishedAt = latestState.endedAt ?: SystemClock.elapsedRealtime()
        val totalSeconds = ((finishedAt - startedAt).coerceAtLeast(0L)) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        callTimer.text = if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    companion object {
        private const val PREFERENCES_NAME = "auto_caller"
        private const val KEY_LAST_NUMBER = "last_number"
        private const val KEY_LAST_SIM_SLOT = "last_sim_slot"
        private const val REQUEST_DIALER_ROLE = 1
        private const val REQUEST_CALL_PERMISSION = 2
        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE
        )
    }
}
