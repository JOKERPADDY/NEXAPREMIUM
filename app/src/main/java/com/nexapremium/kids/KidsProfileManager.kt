package com.nexapremium.kids

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class KidsProfileManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs = context.getSharedPreferences("kids_profile_prefs", Context.MODE_PRIVATE)

    fun isKidsModeEnabled(): Boolean {
        return prefs.getBoolean("kids_mode_enabled", false)
    }

    fun setKidsModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("kids_mode_enabled", enabled).apply()
    }

    fun getPin(): String {
        return prefs.getString("parent_pin", "1234") ?: "1234"
    }

    fun setPin(newPin: String) {
        prefs.edit().putString("parent_pin", newPin).apply()
    }

    fun verifyPin(input: String): Boolean {
        return input == getPin()
    }
}
