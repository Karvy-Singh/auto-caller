package com.example.autocaller.ui

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.telephony.TelephonyManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.example.autocaller.R
import com.example.autocaller.calling.AutoCallController

class MainActivity : Activity() {
    private lateinit var numberInput: EditText
    private lateinit var attemptsInput: EditText
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        numberInput = findViewById(R.id.phoneNumber)
        attemptsInput = findViewById(R.id.maximumAttempts)
        statusText = findViewById(R.id.status)
        numberInput.setText(intent.data?.schemeSpecificPart.orEmpty())

        findViewById<TextView>(R.id.startCalling).setOnClickListener { prepareAndStart() }
        findViewById<TextView>(R.id.stopCalling).setOnClickListener { AutoCallController.stop() }
        findViewById<TextView>(R.id.answerCall).setOnClickListener { AutoCallController.answer() }
        findViewById<TextView>(R.id.hangUp).setOnClickListener { AutoCallController.hangUp() }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun prepareAndStart() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (!roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
            statusText.text = "Select Auto Caller as the default phone app"
            startActivityForResult(
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER),
                REQUEST_DIALER_ROLE
            )
            return
        }

        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQUEST_CALL_PERMISSION)
            return
        }

        val number = numberInput.text.toString().trim()
        val attempts = attemptsInput.text.toString().toIntOrNull()?.coerceIn(1, 10)
        if (number.isEmpty() || attempts == null) {
            Toast.makeText(this, "Enter a number and 1-10 attempts", Toast.LENGTH_SHORT).show()
            return
        }

        val telephonyManager = getSystemService(TelephonyManager::class.java)
        if (telephonyManager.isEmergencyNumber(number)) {
            Toast.makeText(this, "Emergency numbers are not allowed", Toast.LENGTH_SHORT).show()
            return
        }

        AutoCallController.start(applicationContext, number, attempts)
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
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        ) {
            prepareAndStart()
        } else if (requestCode == REQUEST_CALL_PERMISSION) {
            Toast.makeText(this, "Phone permission is required", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateStatus() {
        val roleManager = getSystemService(RoleManager::class.java)
        val hasRole = roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        val hasPermission = checkSelfPermission(Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        statusText.text = "Default phone app: ${if (hasRole) "yes" else "no"}\n" +
            "Phone permission: ${if (hasPermission) "yes" else "no"}"
    }

    companion object {
        private const val REQUEST_DIALER_ROLE = 1
        private const val REQUEST_CALL_PERMISSION = 2
    }
}
