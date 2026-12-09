package dev.shirokai.core

/** Formats cooldown seconds without losing the remaining partial minute or hour. */
fun formatDuration(seconds: Long): String {
    val total = seconds.coerceAtLeast(0)
    return buildList {
        if (total >= 3600) add("${total / 3600}h")
        if (total % 3600 / 60 > 0) add("${total % 3600 / 60}min")
        if (total % 60 > 0 || total == 0L) add("${total % 60}s")
    }.joinToString(" ")
}

/** Shows a route cooldown in whole minutes, rounding up so the message never understates the wait. */
fun formatRouteCooldown(seconds: Long): String {
    val minutes = (seconds.coerceAtLeast(1) - 1) / 60 + 1
    val hours = minutes / 60
    val remainder = minutes % 60
    fun unit(value: Long, singular: String, plural: String) = "$value ${if (value == 1L) singular else plural}"
    return when {
        hours == 0L -> unit(minutes, "minuto", "minutos")
        remainder == 0L -> unit(hours, "hora", "horas")
        else -> "${unit(hours, "hora", "horas")} e ${unit(remainder, "minuto", "minutos")}"
    }
}
