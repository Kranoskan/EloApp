package com.example.myapplication

import com.example.myapplication.ui.game.EloCalculator
import com.example.myapplication.ui.game.Game
import com.example.myapplication.ui.game.MatchPlayer
import com.example.myapplication.ui.game.MatchTeam
import com.example.myapplication.ui.player.PlayerRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class EloCalculatorTest {

    private val sampleGame = Game(id = "game1", name = "Test Game")
    private val sampleTeamGame = Game(id = "game1", name = "Test Game", teams = listOf("Team A", "Team B"))

    @Test
    fun testWeakPlayerWinsAgainstStrongPlayer_eloGainsMore() {
        val weakPlayerId = "p_weak"
        val strongPlayerId = "p_strong"

        val weakPlayerRating = PlayerRating(playerId = weakPlayerId, gameId = sampleGame.id, strength = 1000.0, matchesPlayed = 10)
        val strongPlayerRating = PlayerRating(playerId = strongPlayerId, gameId = sampleGame.id, strength = 1400.0, matchesPlayed = 10)

        val matchPlayers = listOf(
            MatchPlayer(matchId = "m1", playerId = weakPlayerId, score = 10),
            MatchPlayer(matchId = "m1", playerId = strongPlayerId, score = 5)
        )

        val (updatedRatings, _) = EloCalculator.calculateEloChanges(
            sampleGame, emptyList(), matchPlayers,
            mapOf(weakPlayerId to weakPlayerRating, strongPlayerId to strongPlayerRating),
            emptyMap()
        )

        val updatedWeak = updatedRatings.find { it.playerId == weakPlayerId }!!
        val weakGain = updatedWeak.strength - weakPlayerRating.strength

        assertTrue("Weak player gain should be large when defeating strong player", weakGain > 20.0)
    }

    @Test
    fun testStrongPlayerWinsAgainstWeakPlayer_eloGainsLess() {
        val weakPlayerId = "p_weak"
        val strongPlayerId = "p_strong"

        val weakPlayerRating = PlayerRating(playerId = weakPlayerId, gameId = sampleGame.id, strength = 1000.0, matchesPlayed = 10)
        val strongPlayerRating = PlayerRating(playerId = strongPlayerId, gameId = sampleGame.id, strength = 1400.0, matchesPlayed = 10)

        val matchPlayersWeakWins = listOf(
            MatchPlayer(matchId = "m1", playerId = weakPlayerId, score = 10),
            MatchPlayer(matchId = "m1", playerId = strongPlayerId, score = 5)
        )
        val (ratingsWeakWins, _) = EloCalculator.calculateEloChanges(
            sampleGame, emptyList(), matchPlayersWeakWins,
            mapOf(weakPlayerId to weakPlayerRating, strongPlayerId to strongPlayerRating),
            emptyMap()
        )
        val weakWinGain = ratingsWeakWins.find { it.playerId == weakPlayerId }!!.strength - weakPlayerRating.strength

        val matchPlayersStrongWins = listOf(
            MatchPlayer(matchId = "m1", playerId = strongPlayerId, score = 10),
            MatchPlayer(matchId = "m1", playerId = weakPlayerId, score = 5)
        )
        val (ratingsStrongWins, _) = EloCalculator.calculateEloChanges(
            sampleGame, emptyList(), matchPlayersStrongWins,
            mapOf(weakPlayerId to weakPlayerRating, strongPlayerId to strongPlayerRating),
            emptyMap()
        )
        val strongWinGain = ratingsStrongWins.find { it.playerId == strongPlayerId }!!.strength - strongPlayerRating.strength

        assertTrue("Strong player gain ($strongWinGain) should be less than weak player gain ($weakWinGain)", strongWinGain < weakWinGain)
    }

    @Test
    fun testRoleUsedByPlayerPerformingAboveExpectation_roleStrengthIncreases() {
        val p1 = "p1"
        val p2 = "p2"
        val p1Rating = PlayerRating(playerId = p1, gameId = sampleGame.id, strength = 1000.0, matchesPlayed = 10)
        val p2Rating = PlayerRating(playerId = p2, gameId = sampleGame.id, strength = 1400.0, matchesPlayed = 10)

        val matchPlayers = listOf(
            MatchPlayer(matchId = "m1", playerId = p1, score = 10, playerRules = listOf("Invisibilidad")),
            MatchPlayer(matchId = "m1", playerId = p2, score = 5)
        )

        val (_, updatedAttrs) = EloCalculator.calculateEloChanges(
            sampleGame, emptyList(), matchPlayers,
            mapOf(p1 to p1Rating, p2 to p2Rating),
            emptyMap()
        )

        val roleAttr = updatedAttrs.find { it.type == "RULE" && it.name == "Invisibilidad" }!!
        assertTrue("Role strength should increase when user performs better than expected", roleAttr.strength > 0.0)
    }

    @Test
    fun testRoleUsedByPlayerPerformingBelowExpectation_roleStrengthDecreases() {
        val p1 = "p1"
        val p2 = "p2"
        val p1Rating = PlayerRating(playerId = p1, gameId = sampleGame.id, strength = 1400.0, matchesPlayed = 10)
        val p2Rating = PlayerRating(playerId = p2, gameId = sampleGame.id, strength = 1000.0, matchesPlayed = 10)

        val matchPlayers = listOf(
            MatchPlayer(matchId = "m1", playerId = p1, score = 5, playerRules = listOf("Invisibilidad")),
            MatchPlayer(matchId = "m1", playerId = p2, score = 10)
        )

        val (_, updatedAttrs) = EloCalculator.calculateEloChanges(
            sampleGame, emptyList(), matchPlayers,
            mapOf(p1 to p1Rating, p2 to p2Rating),
            emptyMap()
        )

        val roleAttr = updatedAttrs.find { it.type == "RULE" && it.name == "Invisibilidad" }!!
        assertTrue("Role strength should decrease when user performs worse than expected", roleAttr.strength < 0.0)
    }

    @Test
    fun testTurnLearnsBasedOnPlayerPerformance() {
        val p1 = "p1"
        val p2 = "p2"
        val p1Rating = PlayerRating(playerId = p1, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 10)
        val p2Rating = PlayerRating(playerId = p2, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 10)

        val matchPlayers = listOf(
            MatchPlayer(matchId = "m1", playerId = p1, score = 10, turn = 1),
            MatchPlayer(matchId = "m1", playerId = p2, score = 5, turn = 2)
        )

        val (_, updatedAttrs) = EloCalculator.calculateEloChanges(
            sampleGame, emptyList(), matchPlayers,
            mapOf(p1 to p1Rating, p2 to p2Rating),
            emptyMap()
        )

        val turn1 = updatedAttrs.find { it.type == "TURN" && it.name == "Turno 1" }!!
        val turn2 = updatedAttrs.find { it.type == "TURN" && it.name == "Turno 2" }!!

        assertTrue("Turn 1 should gain strength", turn1.strength > 0.0)
        assertTrue("Turn 2 should lose strength", turn2.strength < 0.0)
    }

    @Test
    fun testFactionLearnsBasedOnTeamPerformance() {
        val p1 = "p1"
        val p2 = "p2"
        val p1Rating = PlayerRating(playerId = p1, gameId = sampleTeamGame.id, strength = 1200.0, matchesPlayed = 10)
        val p2Rating = PlayerRating(playerId = p2, gameId = sampleTeamGame.id, strength = 1200.0, matchesPlayed = 10)

        val teams = listOf(
            MatchTeam(matchId = "m1", teamName = "Rojos", score = 10),
            MatchTeam(matchId = "m1", teamName = "Azules", score = 5)
        )
        val matchPlayers = listOf(
            MatchPlayer(matchId = "m1", playerId = p1, teamName = "Rojos"),
            MatchPlayer(matchId = "m1", playerId = p2, teamName = "Azules")
        )

        val (_, updatedAttrs) = EloCalculator.calculateEloChanges(
            sampleTeamGame, teams, matchPlayers,
            mapOf(p1 to p1Rating, p2 to p2Rating),
            emptyMap()
        )

        val redFaction = updatedAttrs.find { it.type == "TEAM" && it.name == "Rojos" }!!
        val blueFaction = updatedAttrs.find { it.type == "TEAM" && it.name == "Azules" }!!

        assertTrue("Winning faction should gain strength", redFaction.strength > 0.0)
        assertTrue("Losing faction should lose strength", blueFaction.strength < 0.0)
    }

    @Test
    fun testTiesProduceHalfOutcome() {
        val p1 = "p1"
        val p2 = "p2"
        val p1Rating = PlayerRating(playerId = p1, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 10)
        val p2Rating = PlayerRating(playerId = p2, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 10)

        val matchPlayers = listOf(
            MatchPlayer(matchId = "m1", playerId = p1, score = 10),
            MatchPlayer(matchId = "m1", playerId = p2, score = 10)
        )

        val (updatedRatings, _) = EloCalculator.calculateEloChanges(
            sampleGame, emptyList(), matchPlayers,
            mapOf(p1 to p1Rating, p2 to p2Rating),
            emptyMap()
        )

        val r1 = updatedRatings.find { it.playerId == p1 }!!
        val r2 = updatedRatings.find { it.playerId == p2 }!!

        assertEquals(1200.0, r1.strength, 0.001)
        assertEquals(1200.0, r2.strength, 0.001)
    }

    @Test
    fun testTeamsConservesRMSCalculation() {
        val s1 = 1000.0
        val s2 = 1400.0
        val expectedRMS = sqrt((1000.0 * 1000.0 + 1400.0 * 1400.0) / 2.0)
        val actualRMS = EloCalculator.calculateBaseTeamStrength(listOf(s1, s2))

        assertEquals(expectedRMS, actualRMS, 0.0001)
    }

    @Test
    fun testMultiRivalMatchDoesNotProduceDisproportionateChanges() {
        val p1 = "p1"
        val p1Rating = PlayerRating(playerId = p1, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 10)

        val players2 = listOf(
            MatchPlayer(matchId = "m1", playerId = p1, score = 10),
            MatchPlayer(matchId = "m1", playerId = "p2", score = 5)
        )
        val ratings2 = mapOf(
            p1 to p1Rating,
            "p2" to PlayerRating(playerId = "p2", gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 10)
        )
        val (res2, _) = EloCalculator.calculateEloChanges(sampleGame, emptyList(), players2, ratings2, emptyMap())
        val delta2 = res2.find { it.playerId == p1 }!!.strength - 1200.0

        val players10 = (1..10).map { idx ->
            MatchPlayer(matchId = "m2", playerId = if (idx == 1) p1 else "p$idx", score = if (idx == 1) 10 else 5)
        }
        val ratings10 = (1..10).associate { idx ->
            val id = if (idx == 1) p1 else "p$idx"
            id to PlayerRating(playerId = id, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 10)
        }
        val (res10, _) = EloCalculator.calculateEloChanges(sampleGame, emptyList(), players10, ratings10, emptyMap())
        val delta10 = res10.find { it.playerId == p1 }!!.strength - 1200.0

        assertEquals(delta2, delta10, 0.0001)
    }

    @Test
    fun testHistoricalRecalculationMatchesSequentialProcessing() {
        val p1 = "p1"
        val p2 = "p2"

        val match1Players = listOf(
            MatchPlayer(matchId = "m1", playerId = p1, score = 10, turn = 1),
            MatchPlayer(matchId = "m1", playerId = p2, score = 5, turn = 2)
        )
        val ratingsStart = mapOf(
            p1 to PlayerRating(playerId = p1, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 0),
            p2 to PlayerRating(playerId = p2, gameId = sampleGame.id, strength = 1200.0, matchesPlayed = 0)
        )

        val (pRatings1, aRatings1) = EloCalculator.calculateEloChanges(sampleGame, emptyList(), match1Players, ratingsStart, emptyMap())

        val pMap1 = pRatings1.associateBy { it.playerId }
        val aMap1 = aRatings1.associateBy { "${it.type}_${it.name}" }

        val match2Players = listOf(
            MatchPlayer(matchId = "m2", playerId = p1, score = 5, turn = 2),
            MatchPlayer(matchId = "m2", playerId = p2, score = 10, turn = 1)
        )
        val (pRatings2, _) = EloCalculator.calculateEloChanges(sampleGame, emptyList(), match2Players, pMap1, aMap1)

        val finalP1 = pRatings2.find { it.playerId == p1 }!!
        val finalP2 = pRatings2.find { it.playerId == p2 }!!

        assertEquals(2, finalP1.matchesPlayed)
        assertEquals(2, finalP2.matchesPlayed)
        assertEquals(finalP1.strength, finalP2.strength, 0.001)
    }
}
