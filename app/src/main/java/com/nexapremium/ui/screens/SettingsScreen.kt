package com.nexapremium.ui.screens

import android.widget.Toast
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.nexapremium.core.ui.theme.*
import com.nexapremium.data.repository.DownloadPreferencesRepository
import com.nexapremium.data.repository.PlaybackPreferencesRepository
import com.nexapremium.data.update.AppUpdateChecker
import com.nexapremium.data.update.AppUpdateInfo
import com.nexapremium.ui.components.AppUpdateDialog
import com.nexapremium.ui.components.TelegramPromptDialog
import com.nexapremium.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val familyModeEnabled by viewModel.familyModeEnabled.collectAsState()
    val wifiOnlyDownloads by viewModel.wifiOnlyDownloads.collectAsState()
    val defaultDownloadQuality by viewModel.defaultDownloadQuality.collectAsState()
    val autoDeleteWatchedEpisodes by viewModel.autoDeleteWatchedEpisodes.collectAsState()
    val defaultPlaybackSpeed by viewModel.defaultPlaybackSpeed.collectAsState()
    val autoPictureInPicture by viewModel.autoPictureInPicture.collectAsState()
    val firebaseUser by viewModel.firebaseUser.collectAsState()
    val accountBusy by viewModel.accountBusy.collectAsState()
    val accountMessage by viewModel.accountMessage.collectAsState()
    val accountInfoVersion by viewModel.accountInfoVersion.collectAsState()
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogContent by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var showTelegramDialog by remember { mutableStateOf(false) }
    var showDownloadQualityMenu by remember { mutableStateOf(false) }
    var showPlaybackSpeedMenu by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val googleWebClientId = remember(context) {
        context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            .takeIf { it != 0 }
            ?.let(context::getString)
    }

    LaunchedEffect(firebaseUser?.uid, firebaseUser?.isEmailVerified) {
        if (firebaseUser?.isEmailVerified == false) {
            viewModel.refreshEmailVerificationStatus(showFeedback = false)
        }
    }

    DisposableEffect(lifecycleOwner, firebaseUser?.uid) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && firebaseUser?.isEmailVerified == false) {
                viewModel.refreshEmailVerificationStatus(showFeedback = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (infoDialogTitle != null && infoDialogContent != null) {
        AlertDialog(
            onDismissRequest = { infoDialogTitle = null },
            title = { Text(text = infoDialogTitle!!, color = PureWhite, style = Typography.titleLarge) },
            text = {
                Text(
                    text = infoDialogContent!!,
                    color = MutedGray,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = { infoDialogTitle = null }) {
                    Text(text = "Close", color = PrimaryRed)
                }
            },
            containerColor = DarkSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    updateInfo?.let { info ->
        AppUpdateDialog(updateInfo = info, onDismiss = { updateInfo = null })
    }

    if (showTelegramDialog) {
        TelegramPromptDialog(onDismiss = { showTelegramDialog = false })
    }

    if (showAccountDialog) {
        key(accountInfoVersion) {
            AccountDialog(
            emailAddress = firebaseUser?.email,
            emailVerified = firebaseUser?.isEmailVerified == true,
            busy = accountBusy,
            message = accountMessage,
            googleWebClientId = googleWebClientId,
            onDismiss = {
                showAccountDialog = false
                viewModel.clearAccountMessage()
            },
            onSignIn = viewModel::signIn,
            onCreateAccount = viewModel::createAccount,
            onPasswordReset = viewModel::sendPasswordReset,
            onResendVerification = viewModel::resendVerificationEmail,
            onRefreshVerification = { viewModel.refreshEmailVerificationStatus() },
            onSignOut = {
                viewModel.signOut()
                scope.launch {
                    runCatching {
                        credentialManager.clearCredentialState(
                            androidx.credentials.ClearCredentialStateRequest()
                        )
                    }
                }
            },
            onGoogleSignIn = {
                val clientId = googleWebClientId
                if (clientId == null) {
                    viewModel.setAccountMessage(
                        "Google sign-in needs the app SHA-1 added in Firebase and an updated google-services.json."
                    )
                } else {
                    scope.launch {
                        viewModel.clearAccountMessage()
                        try {
                            val googleOption = GetGoogleIdOption.Builder()
                                .setServerClientId(clientId)
                                .setFilterByAuthorizedAccounts(false)
                                .setAutoSelectEnabled(false)
                                .build()
                            val request = GetCredentialRequest.Builder()
                                .addCredentialOption(googleOption)
                                .build()
                            val result = credentialManager.getCredential(context, request)
                            val credential = result.credential as? CustomCredential
                            if (credential?.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                throw IllegalStateException("Google did not return an ID credential.")
                            }
                            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                            viewModel.signInWithGoogleIdToken(idToken)
                        } catch (_: GetCredentialCancellationException) {
                            // The user closed the Google account picker.
                        } catch (error: Exception) {
                            viewModel.setAccountMessage(
                                error.localizedMessage ?: "Google sign-in failed. Try again."
                            )
                        }
                    }
                }
            }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text(text = "Settings", style = Typography.headlineLarge, color = PureWhite)
        Spacer(modifier = Modifier.height(24.dp))
        Text("Preferences", color = MutedGray, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Family Mode", color = PureWhite, fontSize = 16.sp)
                    Text(
                        "Uses available provider flags and tags to filter some mature titles. It may miss content or hide safe titles, so it is not a parental control.",
                        color = MutedGray,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
                Switch(
                    checked = familyModeEnabled,
                    onCheckedChange = viewModel::setFamilyModeEnabled,
                    colors = SwitchDefaults.colors(checkedThumbColor = PureWhite, checkedTrackColor = PrimaryRed)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text("Account", color = MutedGray, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            key(accountInfoVersion) {
                SettingsActionRow(
                title = firebaseUser?.email ?: "Sign in or create an account",
                leadingIcon = Icons.Outlined.AccountCircle,
                subtitle = when {
                    firebaseUser == null -> "Use email and password or Google"
                    firebaseUser?.isEmailVerified == true -> "Account signed in"
                    else -> "Signed in · verify your email"
                },
                onClick = {
                    viewModel.clearAccountMessage()
                    showAccountDialog = true
                }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text("Downloads & playback", color = MutedGray, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                PreferenceSwitchRow(
                    title = "Download over Wi-Fi only",
                    subtitle = "Wait for Wi-Fi before starting or resuming downloads.",
                    checked = wifiOnlyDownloads,
                    onCheckedChange = viewModel::setWifiOnlyDownloads
                )
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                Box {
                    SettingsActionRow(
                        title = "Default download quality",
                        subtitle = defaultDownloadQuality,
                        onClick = { showDownloadQualityMenu = true }
                    )
                    DropdownMenu(
                        expanded = showDownloadQualityMenu,
                        onDismissRequest = { showDownloadQualityMenu = false },
                        modifier = Modifier.background(DarkSurface)
                    ) {
                        DownloadPreferencesRepository.DOWNLOAD_QUALITIES.forEach { quality ->
                            DropdownMenuItem(
                                text = { Text(quality, color = PureWhite) },
                                onClick = {
                                    viewModel.setDefaultDownloadQuality(quality)
                                    showDownloadQualityMenu = false
                                }
                            )
                        }
                    }
                }
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                PreferenceSwitchRow(
                    title = "Delete watched episodes",
                    subtitle = "Remove a downloaded episode after playback finishes.",
                    checked = autoDeleteWatchedEpisodes,
                    onCheckedChange = viewModel::setAutoDeleteWatchedEpisodes
                )
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                PreferenceSwitchRow(
                    title = "Enter picture-in-picture automatically",
                    subtitle = "Keep playback in a small window when you leave the player.",
                    checked = autoPictureInPicture,
                    onCheckedChange = viewModel::setAutoPictureInPicture
                )
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                Box {
                    SettingsActionRow(
                        title = "Default playback speed",
                        subtitle = "${defaultPlaybackSpeed}x",
                        onClick = { showPlaybackSpeedMenu = true }
                    )
                    DropdownMenu(
                        expanded = showPlaybackSpeedMenu,
                        onDismissRequest = { showPlaybackSpeedMenu = false },
                        modifier = Modifier.background(DarkSurface)
                    ) {
                        PlaybackPreferencesRepository.PLAYBACK_SPEEDS.forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x", color = PureWhite) },
                                onClick = {
                                    viewModel.setDefaultPlaybackSpeed(speed)
                                    showPlaybackSpeedMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text("App information", color = MutedGray, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                SettingsActionRow(
                    title = "Check for updates",
                    subtitle = if (isCheckingUpdate) "Checking…" else "Installed version ${viewModel.appVersion}",
                    onClick = {
                        if (!isCheckingUpdate) {
                            scope.launch {
                                isCheckingUpdate = true
                                val result = runCatching { AppUpdateChecker.checkUpdate(context) }
                                isCheckingUpdate = false
                                result.onSuccess { info ->
                                    when {
                                        info.checkFailed -> Toast.makeText(context, "Couldn't check for updates. Try again later.", Toast.LENGTH_LONG).show()
                                        info.hasUpdate -> updateInfo = info
                                        else -> Toast.makeText(context, "You're up to date (${info.currentVersion}).", Toast.LENGTH_SHORT).show()
                                    }
                                }.onFailure {
                                    Toast.makeText(context, "Couldn't check for updates. Try again later.", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                )
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                SettingsActionRow(
                    title = "About NEXAPREMIUM",
                    subtitle = "How the app works",
                    onClick = {
                        infoDialogTitle = "About NEXAPREMIUM"
                        infoDialogContent = "NEXAPREMIUM is an Android app for browsing and playing catalog titles. Catalog and stream availability depends on the remote services configured for the app. Watchlist items, playback progress, and downloads are stored on this device."
                    }
                )
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                SettingsActionRow(
                    title = "Data & privacy",
                    subtitle = "What the app stores and sends",
                    onClick = {
                        infoDialogTitle = "Data & privacy"
                        infoDialogContent = "Firebase sign-in is available for your account. Watchlist, playback progress, preferences, and downloads are still stored on this device and are not synced between devices. To load catalog pages, search, title details, playback links, and captions, the app sends requests to its configured remote services. Video and caption data may be served from remote provider hosts. Removing the app removes its private local data and downloads."
                    }
                )
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                SettingsActionRow(
                    title = "Usage terms",
                    subtitle = "Availability and permitted use",
                    onClick = {
                        infoDialogTitle = "Usage terms"
                        infoDialogContent = "Use this app and its connected services only where you are authorized to access them, and follow the applicable service terms and local rules. Catalog listings, playback links, and offline availability are provided by remote services and may change or stop working. Account sign-in is provided by Firebase. Watchlists, playback progress, and downloads remain on this device; downloaded video files are not backed up to the cloud."
                    }
                )
                HorizontalDivider(color = SecondarySurface, thickness = 1.dp)
                SettingsActionRow(
                    title = "Join Telegram Channel",
                    subtitle = "Get updates, movie releases & community support",
                    onClick = { showTelegramDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun AccountDialog(
    emailAddress: String?,
    emailVerified: Boolean,
    busy: Boolean,
    message: String?,
    googleWebClientId: String?,
    onDismiss: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onCreateAccount: (String, String) -> Unit,
    onPasswordReset: (String) -> Unit,
    onResendVerification: () -> Unit,
    onRefreshVerification: () -> Unit,
    onSignOut: () -> Unit,
    onGoogleSignIn: () -> Unit
) {
    var createMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (emailAddress == null) {
                    if (createMode) "Create account" else "Sign in"
                } else {
                    "Your account"
                },
                color = PureWhite,
                style = Typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (emailAddress != null) {
                    Text(emailAddress, color = PureWhite, fontSize = 16.sp)
                    Text(
                        text = if (emailVerified) {
                            "Your email address is verified."
                        } else {
                            "Verify your email address to help secure your account."
                        },
                        color = MutedGray,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    if (!emailVerified) {
                        TextButton(
                            onClick = onResendVerification,
                            enabled = !busy
                        ) {
                            Text("Resend verification email", color = PrimaryRed)
                        }
                        TextButton(
                            onClick = onRefreshVerification,
                            enabled = !busy
                        ) {
                            Text("I've verified my email", color = PrimaryRed)
                        }
                    }
                    Text(
                        "Your watchlist, playback progress, settings, and downloads are stored on this device. Cloud sync has not been set up yet.",
                        color = MutedGray,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                } else {
                    Text(
                        "Sign in to your NexaPremium account.",
                        color = MutedGray,
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            validationMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        label = { Text("Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            validationMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = MutedGray
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    if (createMode) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                validationMessage = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                            label = { Text("Confirm password") },
                            singleLine = true,
                            visualTransformation = if (confirmPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = {
                                    confirmPasswordVisible = !confirmPasswordVisible
                                }) {
                                    Icon(
                                        imageVector = if (confirmPasswordVisible) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = if (confirmPasswordVisible) {
                                            "Hide confirm password"
                                        } else {
                                            "Show confirm password"
                                        },
                                        tint = MutedGray
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                    } else {
                        TextButton(
                            onClick = {
                                if (email.isBlank()) {
                                    validationMessage = "Enter your email first."
                                } else {
                                    validationMessage = null
                                    onPasswordReset(email)
                                }
                            },
                            enabled = !busy
                        ) {
                            Text("Forgot password?", color = PrimaryRed)
                        }
                    }
                    TextButton(
                        onClick = {
                            createMode = !createMode
                            validationMessage = null
                        },
                        enabled = !busy
                    ) {
                        Text(
                            if (createMode) "Already have an account? Sign in"
                            else "New here? Create an account",
                            color = PrimaryRed
                        )
                    }
                    HorizontalDivider(color = SecondarySurface)
                    OutlinedButton(
                        onClick = onGoogleSignIn,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && googleWebClientId != null
                    ) {
                        Text("Continue with Google")
                    }
                    if (googleWebClientId == null) {
                        Text(
                            "To enable Google sign-in, add this app's SHA-1 fingerprint in Firebase Project settings, then replace app/google-services.json with the updated download.",
                            color = MutedGray,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                validationMessage?.let {
                    Text(it, color = PrimaryRed, fontSize = 13.sp)
                }
                message?.let {
                    Text(
                        text = it,
                        color = if (it.contains("failed", ignoreCase = true) ||
                            it.contains("incorrect", ignoreCase = true) ||
                            it.contains("couldn't", ignoreCase = true)
                        ) PrimaryRed else MutedGray,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
                if (busy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = PrimaryRed
                    )
                }
            }
        },
        confirmButton = {
            if (emailAddress != null) {
                TextButton(onClick = onDismiss) {
                    Text("Done", color = PrimaryRed)
                }
            } else {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        if (email.isBlank() || password.isBlank()) {
                            validationMessage = "Enter your email and password."
                        } else if (createMode && password != confirmPassword) {
                            validationMessage = "The passwords do not match."
                        } else {
                            validationMessage = null
                            if (createMode) onCreateAccount(email, password)
                            else onSignIn(email, password)
                        }
                    }
                ) {
                    Text(if (createMode) "Create account" else "Sign in", color = PrimaryRed)
                }
            }
        },
        dismissButton = {
            if (emailAddress != null) {
                TextButton(onClick = onSignOut, enabled = !busy) {
                    Text("Sign out", color = MutedGray)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = MutedGray)
                }
            }
        },
        containerColor = DarkSurface,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = PureWhite, fontSize = 16.sp)
            Text(subtitle, color = MutedGray, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = PureWhite, checkedTrackColor = PrimaryRed)
        )
    }
}

@Composable
fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingIcon?.let { icon ->
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PrimaryRed,
                modifier = Modifier.padding(end = 12.dp).size(24.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = PureWhite, fontSize = 16.sp)
            Text(text = subtitle, color = MutedGray, fontSize = 12.sp)
        }
    }
}
