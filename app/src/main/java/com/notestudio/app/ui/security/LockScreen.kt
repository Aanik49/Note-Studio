package com.notestudio.app.ui.security

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.security.AppLock
import com.notestudio.app.security.PinResult
import kotlinx.coroutines.launch

@Composable
private fun appLock(): AppLock = (LocalContext.current.applicationContext as NoteStudioApp).appLock

fun biometricAvailable(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        context.getSystemService(BiometricManager::class.java)?.let {
            @Suppress("DEPRECATION")
            it.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        } == true

/** Covers the screen until the PIN or fingerprint is given. [onCancel] runs on Back. */
@Composable
fun LockGate(locked: Boolean, onCancel: () -> Unit) {
    val appLock = appLock()
    if (!locked || appLock.unlocked) return
    val context = LocalContext.current
    val settings by appLock.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    val signal = remember { CancellationSignal() }
    DisposableEffect(Unit) { onDispose { signal.cancel() } }

    fun submit() {
        if (checking || pin.isEmpty()) return
        checking = true
        scope.launch {
            message = when (appLock.check(pin)) {
                PinResult.RIGHT -> ""
                PinResult.WRONG -> "Wrong PIN"
                PinResult.WAIT -> "Too many wrong tries. Wait a little, then try again."
            }
            pin = ""
            checking = false
        }
    }

    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("🔒 Enter your PIN", style = MaterialTheme.typography.titleLarge)
                TextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
                Button(onClick = ::submit, enabled = pin.length >= 4 && !checking) { Text("Unlock") }
                if (settings?.biometric == true && biometricAvailable(context)) {
                    TextButton(onClick = { askBiometric(context, signal, appLock::unlock) }) { Text("Use fingerprint or face") }
                }
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    }
}

private fun askBiometric(context: Context, signal: CancellationSignal, onSuccess: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || signal.isCanceled) return
    val executor = context.mainExecutor
    BiometricPrompt.Builder(context)
        .setTitle("Unlock Note Studio")
        .setNegativeButton("Use PIN", executor) { _, _ -> }
        .build()
        .authenticate(
            signal,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                // Failures are shown by the system's own sheet; the PIN stays available.
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            },
        )
}

/** For a private note or folder: blocks screenshots while shown and asks for the PIN if needed. */
@Composable
fun PrivateContent(locked: Boolean, onCancel: () -> Unit) {
    if (!locked) return
    val appLock = appLock()
    DisposableEffect(Unit) {
        appLock.privateScreens++
        onDispose { appLock.privateScreens-- }
    }
    LockGate(true, onCancel)
}

/** Runs an action at once when unlocked or when there is no PIN, else after the PIN is given. */
@Composable
fun rememberPinGuard(): (() -> Unit) -> Unit {
    val appLock = appLock()
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    LockGate(pending != null, onCancel = { pending = null })
    val waiting = pending
    if (waiting != null && appLock.unlocked) {
        LaunchedEffect(waiting) {
            pending = null
            waiting()
        }
    }
    return { action ->
        if (appLock.settings.value?.hasPin != true || appLock.unlocked) action() else pending = action
    }
}
