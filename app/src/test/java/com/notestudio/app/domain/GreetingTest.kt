package com.notestudio.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    @Test
    fun `greeting follows the time of day`() {
        val expected = mapOf(
            4 to "Good Evening!", 5 to "Good Morning!", 11 to "Good Morning!",
            12 to "Good Afternoon!", 16 to "Good Afternoon!", 17 to "Good Evening!",
        )
        expected.forEach { (hour, greeting) -> assertEquals("hour $hour", greeting, greetingFor(hour)) }
    }
}
