package com.nexapremium.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexapremium.BuildConfig
import com.nexapremium.data.repository.DownloadPreferencesRepository
import com.nexapremium.data.repository.FirebaseAccountRepository
import com.nexapremium.data.repository.FamilyModeRepository
import com.nexapremium.data.repository.PlaybackPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val familyModeRepository: FamilyModeRepository,
    private val downloadPreferencesRepository: DownloadPreferencesRepository,
    private val playbackPreferencesRepository: PlaybackPreferencesRepository,
    private val firebaseAccountRepository: FirebaseAccountRepository
) : ViewModel() {
    val appVersion = BuildConfig.VERSION_NAME
    val familyModeEnabled: StateFlow<Boolean> = familyModeRepository.enabled
    val wifiOnlyDownloads: StateFlow<Boolean> = downloadPreferencesRepository.wifiOnly
    val defaultDownloadQuality: StateFlow<String> = downloadPreferencesRepository.defaultQuality
    val autoDeleteWatchedEpisodes: StateFlow<Boolean> = downloadPreferencesRepository.autoDeleteWatchedEpisodes
    val defaultPlaybackSpeed: StateFlow<Float> = playbackPreferencesRepository.defaultSpeed
    val autoPictureInPicture: StateFlow<Boolean> = playbackPreferencesRepository.autoPictureInPicture
    val firebaseUser: StateFlow<FirebaseUser?> = firebaseAccountRepository.currentUser
    private val _accountBusy = MutableStateFlow(false)
    val accountBusy: StateFlow<Boolean> = _accountBusy
    private val _accountMessage = MutableStateFlow<String?>(null)
    val accountMessage: StateFlow<String?> = _accountMessage
    private val _accountInfoVersion = MutableStateFlow(0L)
    val accountInfoVersion: StateFlow<Long> = _accountInfoVersion

    fun setFamilyModeEnabled(enabled: Boolean) {
        familyModeRepository.setEnabled(enabled)
    }

    fun setWifiOnlyDownloads(enabled: Boolean) = downloadPreferencesRepository.setWifiOnly(enabled)
    fun setDefaultDownloadQuality(quality: String) = downloadPreferencesRepository.setDefaultQuality(quality)
    fun setAutoDeleteWatchedEpisodes(enabled: Boolean) = downloadPreferencesRepository.setAutoDeleteWatchedEpisodes(enabled)
    fun setDefaultPlaybackSpeed(speed: Float) = playbackPreferencesRepository.setDefaultSpeed(speed)
    fun setAutoPictureInPicture(enabled: Boolean) = playbackPreferencesRepository.setAutoPictureInPicture(enabled)

    fun signIn(email: String, password: String) = runAccountAction {
        firebaseAccountRepository.signIn(email.trim(), password)
        "Signed in."
    }

    fun createAccount(email: String, password: String) = runAccountAction {
        val verificationSent = firebaseAccountRepository.createAccount(email.trim(), password)
        if (verificationSent) {
            "Account created. Check your email for a verification link."
        } else {
            "Account created, but the verification email could not be sent. You can request it again below."
        }
    }

    fun sendPasswordReset(email: String) = runAccountAction {
        firebaseAccountRepository.sendPasswordReset(email.trim())
        "Password reset email sent."
    }

    fun resendVerificationEmail() = runAccountAction {
        firebaseAccountRepository.resendVerificationEmail()
        "Verification email sent."
    }

    fun refreshEmailVerificationStatus(showFeedback: Boolean = true) {
        if (_accountBusy.value) return
        viewModelScope.launch {
            _accountBusy.value = true
            if (showFeedback) _accountMessage.value = null
            try {
                val verified = firebaseAccountRepository.reloadCurrentUserVerificationStatus()
                _accountInfoVersion.value += 1
                if (showFeedback) {
                    _accountMessage.value = when (verified) {
                        true -> "Email verified. Your account is ready."
                        false -> "Email isn't verified yet. Open the latest verification email, then try again."
                        null -> "Sign in to refresh your verification status."
                    }
                }
            } catch (error: Exception) {
                if (showFeedback) _accountMessage.value = accountErrorMessage(error)
            } finally {
                _accountBusy.value = false
            }
        }
    }

    fun signInWithGoogleIdToken(idToken: String) = runAccountAction {
        firebaseAccountRepository.signInWithGoogleIdToken(idToken)
        "Signed in with Google."
    }

    fun signOut() {
        firebaseAccountRepository.signOut()
        _accountMessage.value = "Signed out."
    }

    fun setAccountMessage(message: String?) {
        _accountMessage.value = message
    }

    fun clearAccountMessage() {
        _accountMessage.value = null
    }

    private fun runAccountAction(action: suspend () -> String) {
        if (_accountBusy.value) return
        viewModelScope.launch {
            _accountBusy.value = true
            _accountMessage.value = null
            try {
                _accountMessage.value = action()
            } catch (error: Exception) {
                _accountMessage.value = accountErrorMessage(error)
            } finally {
                _accountBusy.value = false
            }
        }
    }

    private fun accountErrorMessage(error: Throwable): String {
        val authError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseAuthException>()
            .firstOrNull()
        return when (authError?.errorCode) {
            "ERROR_INVALID_EMAIL" -> "Enter a valid email address."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account already uses that email. Sign in instead."
            "ERROR_WEAK_PASSWORD" -> "Choose a stronger password."
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
                "Email or password is incorrect."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Wait a moment and try again."
            "ERROR_NETWORK_REQUEST_FAILED" -> "Couldn't connect to Firebase. Check your internet connection."
            "ERROR_OPERATION_NOT_ALLOWED" -> "This sign-in method is not enabled in Firebase."
            else -> authError?.localizedMessage ?: error.localizedMessage ?: "Account request failed."
        }
    }
}
