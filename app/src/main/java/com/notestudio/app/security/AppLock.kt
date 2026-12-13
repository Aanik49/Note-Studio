package com.notestudio.app.security

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Base64

private val Context.securityStore by preferencesDataStore("security")

private val HASH = stringPreferencesKey("pinHash")
private val SALT = stringPreferencesKey("pinSalt")
private val APP_LOCK = booleanPreferencesKey("appLock")
private val BIOMETRIC = booleanPreferencesKey("biometric")
private val TIMEOUT = intPreferencesKey("autoLockSeconds")
private val FAILURES = intPreferencesKey("failures")
private val BLOCKED_UNTIL = longPreferencesKey("blockedUntil")

data class LockSettings(
    val hasPin: Boolean = false,
    val appLock: Boolean = false,
    val biometric: Boolean = false,
    val timeoutSeconds: Int = 0,
)

enum class PinResult { RIGHT, WRONG, WAIT }

/** Owns the PIN and whether this run of the app has been unlocked. Only a salted hash is stored. */
class AppLock(context: Context, scope: CoroutineScope) {
    private val store = context.applicationContext.securityStore

    /** Null until read from disk, so nothing private is shown on a guess. */
    val settings = store.data
        .map {
            LockSettings(it[HASH] != null, it[APP_LOCK] ?: false, it[BIOMETRIC] ?: false, it[TIMEOUT] ?: 0)
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    var unlocked by mutableStateOf(false)
        private set

    /** Private notes and folders on screen now; screenshots are blocked while there are any. */
    var privateScreens by mutableIntStateOf(0)

    private var leftAt: Long? = null
    private var leftForPicker = false

    fun unlock() {
        unlocked = true
    }

    fun onLeave(inPicker: Boolean) {
        leftAt = SystemClock.elapsedRealtime()
        leftForPicker = inPicker
    }

    fun onReturn() {
        val left = leftAt ?: return
        leftAt = null
        val timeout = settings.value?.timeoutSeconds ?: 0
        if (shouldRelock(SystemClock.elapsedRealtime() - left, timeout, leftForPicker)) unlocked = false
    }

    suspend fun setPin(pin: String) {
        require(isValidPin(pin))
        val salt = randomBytes(16)
        val hash = withContext(Dispatchers.Default) { derive(pin, salt) }
        store.edit {
            it[SALT] = encode(salt)
            it[HASH] = encode(hash)
            it.remove(FAILURES)
            it.remove(BLOCKED_UNTIL)
        }
        unlocked = true
    }

    /** The caller makes sure no private notes are left. */
    suspend fun removePin() {
        store.edit { it.clear() }
    }

    /** Wrong tries are counted on disk, so restarting the app does not reset them. */
    suspend fun check(pin: String, now: Long = System.currentTimeMillis()): PinResult {
        val saved = store.data.first()
        if (now < (saved[BLOCKED_UNTIL] ?: 0)) return PinResult.WAIT
        val salt = Base64.getDecoder().decode(saved[SALT] ?: return PinResult.WRONG)
        val expected = Base64.getDecoder().decode(saved[HASH] ?: return PinResult.WRONG)
        val right = withContext(Dispatchers.Default) { MessageDigest.isEqual(derive(pin, salt), expected) }
        store.edit {
            if (right) {
                it.remove(FAILURES)
                it.remove(BLOCKED_UNTIL)
            } else {
                val failures = (it[FAILURES] ?: 0) + 1
                it[FAILURES] = failures
                it[BLOCKED_UNTIL] = now + waitAfter(failures)
            }
        }
        if (right) unlocked = true
        return if (right) PinResult.RIGHT else PinResult.WRONG
    }

    suspend fun setAppLock(on: Boolean) {
        store.edit { it[APP_LOCK] = on }
    }

    suspend fun setBiometric(on: Boolean) {
        store.edit { it[BIOMETRIC] = on }
    }

    suspend fun setTimeout(seconds: Int) {
        store.edit { it[TIMEOUT] = seconds }
    }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
}
