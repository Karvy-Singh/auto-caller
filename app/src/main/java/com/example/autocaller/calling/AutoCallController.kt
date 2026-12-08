package com.example.autocaller.calling

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.PhoneNumberUtils

object AutoCallController {
    enum class Phase {
        IDLE, DIALING, RINGING, CONNECTED, ON_HOLD, RETRY_WAIT, ENDED, STOPPED
    }

    data class UiState(
        val number: String = "No active call",
        val phase: Phase = Phase.IDLE,
        val currentAttempt: Int = 0,
        val maximumAttempts: Int = 0,
        val connectedAt: Long? = null,
        val endedAt: Long? = null,
        val hasCall: Boolean = false,
        val retriesActive: Boolean = false,
        val isMuted: Boolean = false,
        val isSpeakerOn: Boolean = false
    )

    interface AudioControl {
        fun changeMuteState(muted: Boolean)
        fun changeSpeakerState(speakerOn: Boolean)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var targetNumber = ""
    private var displayNumber = ""
    private var attemptsRemaining = 0
    private var maximumAttempts = 0
    private var currentAttempt = 0
    private var retriesActive = false
    private var phoneAccount: PhoneAccountHandle? = null
    private var currentCall: Call? = null
    private var phase = Phase.IDLE
    private var connectedAt: Long? = null
    private var endedAt: Long? = null
    private var isMuted = false
    private var isSpeakerOn = false
    private var audioControl: AudioControl? = null
    private var listener: ((UiState) -> Unit)? = null

    fun start(
        context: Context,
        phoneNumber: String,
        maxAttempts: Int,
        selectedPhoneAccount: PhoneAccountHandle
    ) {
        handler.removeCallbacksAndMessages(null)
        appContext = context.applicationContext
        targetNumber = phoneNumber
        displayNumber = phoneNumber
        attemptsRemaining = maxAttempts
        maximumAttempts = maxAttempts
        currentAttempt = 0
        retriesActive = true
        phoneAccount = selectedPhoneAccount
        connectedAt = null
        endedAt = null
        placeNextCall()
    }

    fun onCallFinished(wasAnswered: Boolean) {
        if (!retriesActive || wasAnswered || attemptsRemaining == 0) {
            retriesActive = false
            phase = Phase.ENDED
            publishState()
            return
        }

        phase = Phase.RETRY_WAIT
        publishState()
        handler.postDelayed(::placeNextCall, RETRY_DELAY_MS)
    }

    fun attachCall(call: Call) {
        currentCall = call
        val callNumber = call.details.handle?.schemeSpecificPart
        if (!callNumber.isNullOrBlank()) displayNumber = callNumber
        onCallStateChanged(call, call.state)
    }

    fun onCallStateChanged(call: Call, state: Int) {
        if (currentCall != call) return

        phase = when (state) {
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> Phase.DIALING
            Call.STATE_RINGING -> Phase.RINGING
            Call.STATE_ACTIVE -> Phase.CONNECTED
            Call.STATE_HOLDING -> Phase.ON_HOLD
            Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> Phase.ENDED
            else -> phase
        }

        if (state == Call.STATE_ACTIVE && connectedAt == null) {
            connectedAt = SystemClock.elapsedRealtime()
        }
        if (state == Call.STATE_DISCONNECTED) {
            endedAt = SystemClock.elapsedRealtime()
        }
        publishState()
    }

    fun releaseCall(call: Call) {
        if (currentCall == call) {
            currentCall = null
            isMuted = false
            isSpeakerOn = false
            publishState()
        }
    }

    fun attachAudioControl(control: AudioControl) {
        audioControl = control
    }

    fun detachAudioControl(control: AudioControl) {
        if (audioControl == control) audioControl = null
    }

    fun updateAudioState(muted: Boolean, speakerOn: Boolean) {
        isMuted = muted
        isSpeakerOn = speakerOn
        publishState()
    }

    fun setListener(value: ((UiState) -> Unit)?) {
        listener = value
        value?.invoke(snapshot())
    }

    fun answer() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun hangUp() {
        currentCall?.disconnect()
    }

    fun toggleMute() {
        if (currentCall != null) audioControl?.changeMuteState(!isMuted)
    }

    fun toggleSpeaker() {
        if (currentCall != null) audioControl?.changeSpeakerState(!isSpeakerOn)
    }

    @Suppress("DEPRECATION")
    fun isTargetCall(call: Call): Boolean {
        val calledNumber = call.details.handle?.schemeSpecificPart ?: return false
        return retriesActive &&
            call.details.callDirection == Call.Details.DIRECTION_OUTGOING &&
            PhoneNumberUtils.compare(targetNumber, calledNumber)
    }

    fun stop() {
        retriesActive = false
        attemptsRemaining = 0
        handler.removeCallbacksAndMessages(null)
        if (currentCall == null) phase = Phase.STOPPED
        publishState()
    }

    private fun placeNextCall() {
        val context = appContext ?: return
        if (!retriesActive || attemptsRemaining == 0) return
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            retriesActive = false
            phase = Phase.STOPPED
            publishState()
            return
        }

        attemptsRemaining--
        currentAttempt++
        phase = Phase.DIALING
        connectedAt = null
        endedAt = null
        publishState()

        val telecomManager = context.getSystemService(TelecomManager::class.java)
        val extras = Bundle().apply {
            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, phoneAccount)
        }
        telecomManager.placeCall(Uri.fromParts("tel", targetNumber, null), extras)
    }

    private fun snapshot() = UiState(
        number = displayNumber.ifBlank { "No active call" },
        phase = phase,
        currentAttempt = currentAttempt,
        maximumAttempts = maximumAttempts,
        connectedAt = connectedAt,
        endedAt = endedAt,
        hasCall = currentCall != null,
        retriesActive = retriesActive,
        isMuted = isMuted,
        isSpeakerOn = isSpeakerOn
    )

    private fun publishState() {
        listener?.invoke(snapshot())
    }

    private const val RETRY_DELAY_MS = 5_000L
}
