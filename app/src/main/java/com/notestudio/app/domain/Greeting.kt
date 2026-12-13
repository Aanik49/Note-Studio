package com.notestudio.app.domain

fun greetingFor(hourOfDay: Int): String = when (hourOfDay) {
    in 5..11 -> "Good Morning!"
    in 12..16 -> "Good Afternoon!"
    else -> "Good Evening!"
}
