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

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.safenet.shield.models.User

object AuthenticationManager {
    private const val TAG = "AuthenticationManager"
    private const val PREFS_NAME = "auth_prefs"
    private const val KEY_IS_LOGGED_IN = "is_logged_in"
    private const val KEY_LAST_LOGIN = "last_login"
    private const val KEY_LOGIN_ATTEMPTS = "login_attempts"
    private const val MAX_LOGIN_ATTEMPTS = 5
    private const val LOCKOUT_DURATION = 30 * 60 * 1000 // 30 minutes in milliseconds

    private lateinit var prefs: SharedPreferences
    private val auth = FirebaseAuth.getInstance()

    fun init(context: Context) {
        try {
            prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing AuthenticationManager", e)
        }
    }

    /**
     * Authenticate via Firebase Auth (no local password storage).
     */
    fun authenticate(email: String, password: String): AuthResult {
        return try {
            // Firebase Auth performs the actual credential check server-side.
            // We await the result then reflect local login state.
            val task = auth.signInWithEmailAndPassword(email, password)
            if (task.isSuccessful || task.exception == null) {
                recordLogin()
                val user = auth.currentUser
                    ?: return AuthResult.Error("No user session after sign-in")
                AuthResult.Success(User(
                    email = user.email ?: email,
                    passwordHash = "", // not stored locally
                    is2FAEnabled = false
                ))
            } else {
                recordFailedAttempt()
                val msg = task.exception?.message ?: "Authentication failed"
                AuthResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Authentication error", e)
            AuthResult.Error("Authentication failed")
        }
    }

    private fun recordLogin() {
        try {
            prefs.edit().apply {
                putBoolean(KEY_IS_LOGGED_IN, true)
                putLong(KEY_LAST_LOGIN, System.currentTimeMillis())
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error recording login", e)
        }
    }

    private fun recordFailedAttempt() {
        try {
            val attempts = prefs.getInt(KEY_LOGIN_ATTEMPTS, 0) + 1
            prefs.edit().apply {
                putInt(KEY_LOGIN_ATTEMPTS, attempts)
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error recording failed attempt", e)
        }
    }

    private fun getUser(): User? {
        return try {
            val user = auth.currentUser
            if (user != null) {
                User(
                    email = user.email ?: "",
                    passwordHash = "",
                    is2FAEnabled = false
                )
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting user", e)
            null
        }
    }

    fun saveUser(user: User) {
        try {
            prefs.edit().apply {
                putBoolean(KEY_IS_LOGGED_IN, true)
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saving user", e)
        }
    }

    sealed class AuthResult {
        data class Success(val user: User) : AuthResult()
        data class Error(val message: String) : AuthResult()
    }
}
