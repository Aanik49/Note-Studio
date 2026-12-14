package com.notestudio.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PremiumTest {
    private fun owned(paid: Boolean = true, renewing: Boolean = true, product: String = PREMIUM_PRODUCT) =
        Owned(listOf(product), paid, renewing)

    @Test
    fun planFollowsThePurchase() {
        assertEquals(Plan.FREE, planOf(emptyList()))
        assertEquals(Plan.FREE, planOf(listOf(owned(product = "other"))))
        assertEquals(Plan.ACTIVE, planOf(listOf(owned())))
        assertEquals(Plan.ENDING, planOf(listOf(owned(renewing = false))))
        assertEquals(Plan.PENDING, planOf(listOf(owned(paid = false))))
        assertEquals(Plan.ACTIVE, planOf(listOf(owned(paid = false), owned())))
        assertEquals(false, Plan.PENDING.isPremium)
    }

    @Test
    fun offerNamesEveryPrice() {
        assertEquals("$2.00 per month", offerLabel(listOf(Phase("$2.00", 2_000_000, "P1M"))))
        assertEquals(
            "Free for week, then $20.00 per year",
            offerLabel(listOf(Phase("Free", 0, "P1W"), Phase("$20.00", 20_000_000, "P1Y"))),
        )
        assertEquals("3 months", periodLabel("P3M"))
        assertEquals("odd", periodLabel("odd"))
    }
}
