package com.notestudio.app.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

class SecurityTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val crypto = Crypto { key }

    @Test
    fun `sealed text opens again and never looks the same twice`() {
        val first = crypto.seal("secret ✓")
        assertFalse("secret" in first)
        assertFalse(first == crypto.seal("secret ✓"))
        assertEquals("secret ✓", crypto.open(first))
    }

    @Test
    fun `tampering, a wrong context and a wrong password are refused`() {
        val sealed = crypto.encrypt(byteArrayOf(1, 2, 3), "a")
        assertThrows(AEADBadTagException::class.java) { crypto.decrypt(sealed, "b") }
        sealed[sealed.lastIndex] = (sealed.last() + 1).toByte()
        assertThrows(AEADBadTagException::class.java) { crypto.decrypt(sealed, "a") }

        val salt = randomBytes(16)
        val right = Crypto { passwordKey("right", salt, 1000) }
        val data = right.encrypt(byteArrayOf(9))
        assertArrayEquals(byteArrayOf(9), right.decrypt(data))
        assertThrows(AEADBadTagException::class.java) { Crypto { passwordKey("wrong", salt, 1000) }.decrypt(data) }
    }

    @Test
    fun `pins, waiting and relocking`() {
        assertTrue(isValidPin("1234"))
        assertFalse(isValidPin("123"))
        assertFalse(isValidPin("12a4"))
        assertEquals(0L, waitAfter(4))
        assertTrue(waitAfter(5) > 0)

        assertTrue(shouldRelock(0, 0, inPicker = false))
        assertFalse(shouldRelock(30_000, 60, inPicker = false))
        assertTrue(shouldRelock(60_000, 60, inPicker = false))
        // A picker the app opened does not lock it at once, but not forever either.
        assertFalse(shouldRelock(30_000, 0, inPicker = true))
        assertTrue(shouldRelock(10 * 60_000, 0, inPicker = true))
    }
}
