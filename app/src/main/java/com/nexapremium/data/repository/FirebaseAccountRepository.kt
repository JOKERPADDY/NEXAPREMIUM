package com.nexapremium.data.repository

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAccountRepository @Inject constructor() {
    private val auth = FirebaseAuth.getInstance()
    private val _currentUser = MutableStateFlow(auth.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _currentUser.value = firebaseAuth.currentUser
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    suspend fun createAccount(email: String, password: String): Boolean = withContext(Dispatchers.IO) {
        val user = Tasks.await(auth.createUserWithEmailAndPassword(email, password)).user
            ?: error("Firebase did not return the new account.")
        runCatching {
            Tasks.await(user.sendEmailVerification())
        }.isSuccess
    }

    suspend fun signIn(email: String, password: String) = withContext(Dispatchers.IO) {
        Tasks.await(auth.signInWithEmailAndPassword(email, password))
    }

    suspend fun sendPasswordReset(email: String) = withContext(Dispatchers.IO) {
        Tasks.await(auth.sendPasswordResetEmail(email))
    }

    suspend fun resendVerificationEmail() = withContext(Dispatchers.IO) {
        val user = auth.currentUser ?: error("Sign in before requesting a verification email.")
        Tasks.await(user.sendEmailVerification())
    }

    suspend fun reloadCurrentUserVerificationStatus(): Boolean? = withContext(Dispatchers.IO) {
        val user = auth.currentUser ?: return@withContext null
        Tasks.await(user.reload())
        auth.currentUser?.isEmailVerified
    }

    suspend fun signInWithGoogleIdToken(idToken: String) = withContext(Dispatchers.IO) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        Tasks.await(auth.signInWithCredential(credential))
    }

    fun signOut() {
        auth.signOut()
    }
}
