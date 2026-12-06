package com.example.autocaller.calling

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.PhoneNumberUtils

object AutoCallController {
    private val handler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var number = ""
    private var attemptsRemaining = 0
    private var stopped = true
    private var currentCall: Call? = null

    fun start(context: Context, phoneNumber: String, maxAttempts: Int) {
        stop()
        appContext = context.applicationContext
        number = phoneNumber
        attemptsRemaining = maxAttempts
        stopped = false
        placeNextCall()
    }

    fun onCallFinished(wasAnswered: Boolean) {
        if (stopped || wasAnswered || attemptsRemaining == 0) {
            stop()
            return
        }
        handler.postDelayed(::placeNextCall, RETRY_DELAY_MS)
    }

    fun attachCall(call: Call) {
        currentCall = call
    }

    fun releaseCall(call: Call) {
        if (currentCall == call) currentCall = null
    }

    fun answer() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun hangUp() {
        currentCall?.disconnect()
    }

    @Suppress("DEPRECATION")
    fun isTargetCall(call: Call): Boolean {
        val calledNumber = call.details.handle?.schemeSpecificPart ?: return false
        return !stopped &&
            call.details.callDirection == Call.Details.DIRECTION_OUTGOING &&
            PhoneNumberUtils.compare(number, calledNumber)
    }

    fun stop() {
        stopped = true
        attemptsRemaining = 0
        handler.removeCallbacksAndMessages(null)
    }

    private fun placeNextCall() {
        val context = appContext ?: return
        if (stopped || attemptsRemaining == 0) return
        attemptsRemaining--
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        telecomManager.placeCall(Uri.fromParts("tel", number, null), null)
    }

    private const val RETRY_DELAY_MS = 5_000L
}
