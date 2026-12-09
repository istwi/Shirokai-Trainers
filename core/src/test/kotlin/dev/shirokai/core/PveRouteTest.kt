package dev.shirokai.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.UUID
import kotlin.test.*

class PveRouteTest {
    @TempDir lateinit var root: Path

    @Test fun progressionCooldownAndClaimsSurviveRestart() {
        val store = JsonStore(root)
        val id = UUID.randomUUID()
        val other = UUID.randomUUID()
        val time = 1000L
        val route = PveRoute(1, 1, 3600, 1.25)
        val next = PveRoute(2, 1, 10800, 1.5)
        val reward = Reward("cash", RewardKind.COMMAND, "eco deposit 3000 impactor:dollars %player%")
        val difficulty = Difficulty(team = listOf(PokemonSpec()), cooldownSeconds = 0,
            winRewards = listOf(RewardGroup("victory", rewards = listOf(reward))))
        fun finish(step: Int, outcome: Outcome, now: Long): PlayerProgress {
            val ledger = BattleLedger(store)
            val battle = BattleSession(UUID.randomUUID(), id,
                Trainer("npc$step", difficulties = listOf(difficulty), route = route.copy(step = step)), difficulty, now)
            val p = store.loadPlayer(id)
            ledger.reserve(battle)
            return ledger.finish(battle.id, outcome, PlayerContext(id, "Tester", p, emptyMap(), 0) { false }, now)
        }
        assertNotNull(next.missing(store.loadPlayer(id), time))
        assertNull(route.missing(store.loadPlayer(id), time))
        assertTrue(finish(2, Outcome.WIN, time).deliveries.isEmpty())
        assertTrue(finish(1, Outcome.LOSS, time).deliveries.isEmpty())
        val restart = time + 3600000
        for (step in 1..5) assertEquals(step, finish(step, Outcome.WIN, restart).deliveries.size)
        val persisted = JsonStore(root).loadPlayer(id)
        assertNull(next.missing(persisted, restart))
        assertNotNull(next.missing(store.loadPlayer(other), time))
        assertNotNull(route.missing(persisted, restart + 3599999))
        assertNull(route.missing(persisted, restart + 3600000))
        assertEquals(5, finish(1, Outcome.WIN, restart).deliveries.size)
        assertEquals(6, finish(1, Outcome.WIN, restart + 3600000).deliveries.size)
    }

    @Test fun routeExperienceIsBounded() {
        assertEquals(125, PveRoute(1, 1, 3600, 1.25).scaleExperience(100))
        assertEquals(150, PveRoute(2, 1, 10800, 1.5).scaleExperience(100))
        assertEquals(175, PveRoute(3, 1, 28800, 1.75).scaleExperience(100))
        assertEquals(Int.MAX_VALUE, PveRoute(4, 1, 86400, 2.0).scaleExperience(Int.MAX_VALUE))
    }

    @Test fun routeCooldownUsesReadablePortugueseTime() {
        assertEquals("1 minuto", formatRouteCooldown(1))
        assertEquals("30 minutos", formatRouteCooldown(1800))
        assertEquals("1 hora", formatRouteCooldown(3599))
        assertEquals("2 horas e 1 minuto", formatRouteCooldown(7201))
        val progress = PlayerProgress(UUID.randomUUID())
        progress.trainers["pve-route/1"] = TrainerProgress(cooldowns = mutableMapOf("cycle" to 3_600_000))
        assertEquals("Rota em recarga por mais 1 hora.", PveRoute(1, 1, 3600, 1.25).missing(progress, 1000))
    }

    @Test fun defeatResetsAllRouteProgressButKeepsExistingCooldowns() {
        val store = JsonStore(root)
        val player = UUID.randomUUID()
        val difficulty = Difficulty(team = listOf(PokemonSpec()), cooldownSeconds = 0)
        fun fight(routeNumber: Int, step: Int, outcome: Outcome, now: Long) {
            val route = PveRoute(routeNumber, step, listOf(3600L, 10800L, 28800L, 86400L)[routeNumber - 1],
                listOf(1.25, 1.5, 1.75, 2.0)[routeNumber - 1])
            val trainer = Trainer("route_${routeNumber}_npc_$step", difficulties = listOf(difficulty), route = route)
            val session = BattleSession(UUID.randomUUID(), player, trainer, difficulty, now)
            val ledger = BattleLedger(store)
            ledger.reserve(session)
            ledger.finish(session.id, outcome, PlayerContext(player, "Tester", store.loadPlayer(player), emptyMap(), 0) { false }, now)
        }
        fight(1, 1, Outcome.FLED, 1000)
        val afterFlee = store.loadPlayer(player)
        assertEquals(1, afterFlee.trainers["route_1_npc_1"]?.losses)
        assertEquals(0, afterFlee.trainers["pve-route/1"]?.wins ?: 0)
        assertNotNull(PveRoute(1, 1, 3600, 1.25).missing(afterFlee, 1001))
        assertEquals("§aVolte ao início da Rota Fácil.", PveRoute(1, 2, 3600, 1.25).missing(afterFlee, 1001))
        assertNull(PveRoute(1, 1, 3600, 1.25).missing(afterFlee, 3_601_000))
        assertEquals("§aVolte ao início da Rota Fácil.", PveRoute(1, 2, 3600, 1.25).missing(afterFlee, 3_601_000))
        for (step in 1..5) fight(1, step, Outcome.WIN, 3_601_000)
        val firstDone = store.loadPlayer(player)
        assertNotNull(PveRoute(1, 1, 3600, 1.25).missing(firstDone, 3_601_001))
        assertNull(PveRoute(2, 1, 10800, 1.5).missing(firstDone, 3_601_001))
        fight(2, 1, Outcome.WIN, 3_602_000)
        fight(2, 2, Outcome.LOSS, 3_602_001)
        val afterLoss = store.loadPlayer(player)
        assertEquals(0, afterLoss.trainers["pve-route/2"]?.wins)
        assertNull(afterLoss.trainers["pve-route/1"]?.firstWin)
        assertEquals(0, afterLoss.trainers["pve-route/1"]?.wins)
        assertNotNull(PveRoute(1, 1, 3600, 1.25).missing(afterLoss, 3_602_002))
        assertEquals("§aVolte ao início da Rota Fácil.",
            PveRoute(2, 1, 10800, 1.5).missing(afterLoss, 3_602_002))
        assertNull(PveRoute(1, 1, 3600, 1.25).missing(afterLoss, 7_202_001))
        fight(1, 1, Outcome.WIN, 7_202_001)
        fight(1, 2, Outcome.FLED, 7_202_002)
        assertEquals(0, store.loadPlayer(player).trainers["pve-route/1"]?.wins)
        assertNotNull(PveRoute(1, 1, 3600, 1.25).missing(store.loadPlayer(player), 7_202_003))
    }

    @Test fun externallySuppliedTeamsLoadThroughProductionJsonStore() {
        val external = Path.of("../examples/pve-rotas/shirokai_trainers")
        val loaded = JsonStore(external).loadTrainers()
        val routes = loaded.values.filter { it.route != null }
        assertEquals(20, routes.size)
        assertEquals(116, routes.sumOf { it.difficulties.single().team.size })
    }
}
