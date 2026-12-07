package com.example.autocaller.calling

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService
import com.example.autocaller.ui.MainActivity

class AutoCallService : InCallService() {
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
