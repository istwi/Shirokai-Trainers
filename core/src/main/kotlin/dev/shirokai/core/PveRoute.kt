package dev.shirokai.core

data class PveRoute(val number: Int, val step: Int, val cooldownSeconds: Long, val experienceMultiplier: Double) {
    val key: String get() = "pve-route/$number"
    private val prompt: String get() = promptFor(number)

    private fun promptFor(route: Int): String = listOf(
        "§aDesafie o próximo treinador da Rota Fácil.",
        "§eDesafie o próximo treinador da Rota Média.",
        "§6Desafie o próximo treinador da Rota Avançada.",
        "§cDesafie o próximo treinador da Rota Difícil."
    )[route - 1]

    fun validate() {
        require(number in 1..4 && step in 1..5)
        require(cooldownSeconds == listOf(3600L, 10800L, 28800L, 86400L)[number - 1])
        require(experienceMultiplier == listOf(1.25, 1.5, 1.75, 2.0)[number - 1])
    }

    fun missing(progress: PlayerProgress, now: Long): String? {
        if (number > 1 && progress.trainers["pve-route/${number - 1}"]?.firstWin == null) {
            return promptFor(number - 1)
        }
        val state = progress.trainers[key]
        val remaining = (state?.cooldowns?.get("cycle") ?: 0L) - now
        if (remaining > 0) return "Rota em recarga por mais ${(remaining + 999) / 1000} s."
        val next = (state?.wins ?: 0) % 5 + 1
        return if (step == next) null else prompt
    }

    fun recordWin(progress: PlayerProgress, now: Long) {
        val state = progress.trainers.getOrPut(key) { TrainerProgress() }
        state.wins = step
        if (step == 5) {
            if (state.firstWin == null) state.firstWin = now
            state.cooldowns["cycle"] = now + cooldownSeconds * 1000
        }
    }

    fun scaleExperience(experience: Int): Int =
        (experience * experienceMultiplier).coerceIn(0.0, Int.MAX_VALUE.toDouble()).toInt()
}
