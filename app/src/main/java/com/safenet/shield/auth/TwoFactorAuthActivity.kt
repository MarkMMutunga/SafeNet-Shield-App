/*
 * SafeNet Shield - Personal Safety & Security Application
 * 
 * Copyright (c) 2024 Mark Mikile Mutunga
 * Email: markmiki03@gmail.com
 * Phone: +254 707 678 643
 * 
 * All rights reserved. This software and associated documentation files (the "Software"),
 * are proprietary to Mark Mikile Mutunga. Unauthorized copying, distribution, or modification
 * of this software is strictly prohibited without explicit written permission from the author.
 * 
 * This software is provided "as is", without warranty of any kind, express or implied,
 * including but not limited to the warranties of merchantability, fitness for a particular
 * purpose and noninfringement. In no event shall the author be liable for any claim,
 * damages or other liability, whether in an action of contract, tort or otherwise,
 * arising from, out of or in connection with the software or the use or other dealings
 * in the software.
 */
package com.safenet.shield.auth

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.safenet.shield.MainActivity
import com.safenet.shield.databinding.ActivityTwoFactorAuthBinding
import com.safenet.shield.utils.SecurityUtils
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanIntentResult
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class TwoFactorAuthActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTwoFactorAuthBinding
    private lateinit var securityUtils: SecurityUtils
    private val TAG = "TwoFactorAuth"
    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result: ScanIntentResult ->
        if (result.contents == null) {
            Toast.makeText(this, "Cancelled", Toast.LENGTH_LONG).show()
        } else {
            try {
                val json = JSONObject(result.contents)
                val secret = json.getString("secret")
                securityUtils.enable2FA(secret)
                Toast.makeText(this, "2FA setup successful", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Invalid QR code", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTwoFactorAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Set up toolbar with back navigation
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeAsUpIndicator(com.safenet.shield.R.drawable.ic_arrow_back)

        securityUtils = SecurityUtils.getInstance(this)
        setupClickListeners()
    }

    private fun setupClickListeners() {
        binding.btnVerify.setOnClickListener {
            verifyCode()
        }

        binding.btnScanQr.setOnClickListener {
            startQRScanner()
        }
    }

    private fun verifyCode() {
        val code = binding.etVerificationCode.text.toString()
        if (code.length != 6 || !code.all { it.isDigit() }) {
            binding.tilVerificationCode.error = "Please enter a valid 6-digit code"
            return
        }

        val secret = securityUtils.get2FASecret()
        if (secret.isNullOrEmpty()) {
            binding.tilVerificationCode.error = "2FA is not set up"
            return
        }

        // Real TOTP verification (RFC 6238)
        val isValid = verifyTotpCode(secret, code)

        if (isValid) {
            Toast.makeText(this, "2FA verification successful", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        } else {
            binding.tilVerificationCode.error = "Invalid verification code"
        }
    }

    private fun verifyTotpCode(secret: String, code: String): Boolean {
        return try {
            val key = Base32.decode(secret)
            val timeStep = System.currentTimeMillis() / 30000L
            val currentCode = generateTotp(key, timeStep)
            // Allow a one-step window to account for clock skew
            currentCode == code || generateTotp(key, timeStep - 1) == code || generateTotp(key, timeStep + 1) == code
        } catch (e: Exception) {
            Log.e(TAG, "TOTP verification failed", e)
            false
        }
    }

    private fun generateTotp(key: ByteArray, timeStep: Long): String {
        val timeBytes = ByteArray(8)
        for (i in 7 downTo 0) {
            timeBytes[i] = (timeStep shr (i * 8)).toByte()
        }
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(timeBytes)
        val offset = (hash[hash.size - 1] and 0xFF) and 0x0F
        var binary =
            ((hash[offset] and 0x7F) shl 24) or
                ((hash[offset + 1] and 0xFF) shl 16) or
                ((hash[offset + 2] and 0xFF) shl 8) or
                (hash[offset + 3] and 0xFF)
        binary %= 1000000
        return "%06d".format(binary)
    }

    private fun startQRScanner() {
        val options = ScanOptions()
        options.setPrompt("Scan QR Code")
        options.setBeepEnabled(false)
        options.setBarcodeImageEnabled(true)
        barcodeLauncher.launch(options)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                onBackPressed()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    /**
     * Base32 decoder for TOTP secrets.
     */
    private object Base32 {
        private val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

        fun decode(secret: String): ByteArray {
            val clean = secret.uppercase().replace("=", "").replace(" ", "")
            var bits = 0
            var value = 0
            val output = mutableListOf<Byte>()
            for (c in clean) {
                val index = alphabet.indexOf(c)
                if (index < 0) continue
                bits = bits shl 5 or index
                value += 5
                if (value >= 8) {
                    value -= 8
                    output.add((bits shr value and 0xFF).toByte())
                }
            }
            return output.toByteArray()
        }
    }
}
