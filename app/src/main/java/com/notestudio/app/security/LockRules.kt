package com.notestudio.app.security

private const val FREE_TRIES = 5
private const val WAIT_MILLIS = 30_000L

/** Time given to a system picker the app opened itself. */
private const val PICKER_GRACE_MILLIS = 2 * 60_000L

val AUTO_LOCK_CHOICES = listOf(0 to "Immediately", 60 to "After 1 minute", 300 to "After 5 minutes")

fun isValidPin(pin: String) = pin.length in 4..8 && pin.all(Char::isDigit)

/** How long to refuse further tries after [failures] wrong PINs in a row. */
fun waitAfter(failures: Int): Long = if (failures < FREE_TRIES) 0 else WAIT_MILLIS

/** Whether coming back after [awayMillis] needs the PIN again. */
fun shouldRelock(awayMillis: Long, timeoutSeconds: Int, inPicker: Boolean): Boolean {
    val allowed = timeoutSeconds * 1000L
    return awayMillis >= if (inPicker) maxOf(allowed, PICKER_GRACE_MILLIS) else allowed
}
