package com.notestudio.app.data

import com.notestudio.app.security.Crypto
import com.notestudio.app.security.deviceKey

/** A real Keystore key under its own name, so tests never touch the app's key. */
val testCrypto = Crypto { deviceKey("test-private-notes") }
