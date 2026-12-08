package com.example.autocaller.calling

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.example.autocaller.ui.MainActivity

class AutoCallService : InCallService(), AutoCallController.AudioControl {
    override fun onCreate() {
        super.onCreate()
        AutoCallController.attachAudioControl(this)
    }

    override fun onDestroy() {
        AutoCallController.detachAudioControl(this)
        super.onDestroy()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        AutoCallController.updateAudioState(
            muted = audioState.isMuted,
            speakerOn = audioState.route == CallAudioState.ROUTE_SPEAKER
        )
    }

    override fun changeMuteState(muted: Boolean) {
        setMuted(muted)
    }

    @Suppress("DEPRECATION")
    override fun changeSpeakerState(speakerOn: Boolean) {
        setAudioRoute(
            if (speakerOn) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
        )
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        AutoCallController.attachCall(call)
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        })

        val isTarget = AutoCallController.isTargetCall(call)
        var answered = call.state == Call.STATE_ACTIVE
        var finished = false

        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(changedCall: Call, state: Int) {
                AutoCallController.onCallStateChanged(changedCall, state)
                if (state == Call.STATE_ACTIVE) answered = true
                if (state == Call.STATE_DISCONNECTED && !finished) {
                    finished = true
                    changedCall.unregisterCallback(this)
                    AutoCallController.releaseCall(changedCall)
                    if (isTarget) AutoCallController.onCallFinished(answered)
                }
            }
        })
    }
}
