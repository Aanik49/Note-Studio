package com.notestudio.app.domain

/** The subscription's product ID; it must match the one created in Play Console. */
const val PREMIUM_PRODUCT = "premium"

/** What the user has. ENDING is paid for but will not renew; PENDING is not paid yet. */
enum class Plan {
    FREE, PENDING, ACTIVE, ENDING;

    val isPremium: Boolean get() = this == ACTIVE || this == ENDING
}

/** One purchase as Google Play reports it. */
data class Owned(val products: List<String>, val paid: Boolean, val renewing: Boolean)

/** Play leaves out expired, paused and on-hold subscriptions, so no purchase means free. */
fun planOf(purchases: List<Owned>): Plan {
    val ours = purchases.filter { PREMIUM_PRODUCT in it.products }
    return when {
        ours.any { it.paid && it.renewing } -> Plan.ACTIVE
        ours.any { it.paid } -> Plan.ENDING
        ours.isNotEmpty() -> Plan.PENDING
        else -> Plan.FREE
    }
}

/** An ISO 8601 billing period such as P1M, in words. */
fun periodLabel(period: String): String {
    val match = Regex("P(\\d+)([DWMY])").matchEntire(period) ?: return period
    val count = match.groupValues[1].toInt()
    val unit = when (match.groupValues[2]) {
        "D" -> "day"
        "W" -> "week"
        "M" -> "month"
        else -> "year"
    }
    return if (count == 1) unit else "$count ${unit}s"
}

/** One priced step of an offer; [micros] is zero for a free trial. */
data class Phase(val price: String, val micros: Long, val period: String)

/** What the user will pay, every step of it, so a trial never hides the price that follows. */
fun offerLabel(phases: List<Phase>): String = phases.withIndex().joinToString(", then ") { (index, phase) ->
    val period = periodLabel(phase.period)
    when {
        phase.micros == 0L -> "free for $period"
        index == phases.lastIndex -> "${phase.price} per $period"
        else -> "${phase.price} for $period"
    }
}.replaceFirstChar { it.uppercase() }
