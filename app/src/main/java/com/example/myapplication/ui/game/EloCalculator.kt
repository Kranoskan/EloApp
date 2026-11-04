package com.example.myapplication.ui.game

import com.example.myapplication.ui.player.PlayerRating
import kotlin.math.pow
import kotlin.math.sqrt

object EloCalculator {

    fun getKFactor(matchesPlayed: Int): Int {
        return when {
            matchesPlayed <= 5 -> 60
            matchesPlayed <= 15 -> 40
            matchesPlayed <= 50 -> 32
            else -> 20
        }
    }

    fun calculateExpectedOutcome(ratingA: Double, ratingB: Double): Double {
        return 1.0 / (1.0 + 10.0.pow((ratingB - ratingA) / 400.0))
    }

    /**
     * Fuerza Base del Equipo usando media cuadrática (RMS)
     */
    fun calculateBaseTeamStrength(playerStrengths: List<Double>): Double {
        if (playerStrengths.isEmpty()) return 0.0
        val sumSquares = playerStrengths.sumOf { it * it }
        return sqrt(sumSquares / playerStrengths.size)
    }

    fun extractStrength(text: String): Double {
        val regex = Regex("""\(([+-]?\d+)\)""")
        val match = regex.find(text)
        return match?.groupValues?.get(1)?.toDouble() ?: 0.0
    }

    private data class InternalTeamData(
        val teamId: String,
        val teamName: String,
        val players: List<MatchPlayer>,
        val score: Double,
        val basePlayerElos: List<Double>,
        val functionalStrengths: List<Double>,
        val teamRMSStrength: Double,
        val factionBonus: Double,
        val factionLearnedElo: Double,
        val finalTeamStrength: Double
    )

    /**
     * Calcula los cambios de Elo para jugadores y atributos en una partida.
     */
    fun calculateEloChanges(
        game: Game,
        teams: List<MatchTeam>,
        matchPlayers: List<MatchPlayer>,
        playerRatings: Map<String, PlayerRating>,
        attributeRatings: Map<String, AttributeRating>
    ): Pair<List<PlayerRating>, List<AttributeRating>> {
        if (matchPlayers.isEmpty()) {
            return Pair(emptyList(), emptyList())
        }

        // 1. Construir equipos activos y sus Fuerzas Funcionales
        val isTeamGame = game.teams != null && teams.isNotEmpty()

        val activeTeams = if (isTeamGame) {
            teams.map { mt ->
                val teamMembers = matchPlayers.filter { it.teamName == mt.teamName }
                val basePlayerElos = teamMembers.map { mp ->
                    playerRatings[mp.playerId]?.strength ?: 1200.0
                }
                val functionalStrengths = teamMembers.map { mp ->
                    val baseElo = playerRatings[mp.playerId]?.strength ?: 1200.0
                    val ruleFixedMod = mp.playerRules?.sumOf { extractStrength(it) } ?: 0.0
                    val ruleLearnedElo = mp.playerRules?.sumOf { ruleName ->
                        attributeRatings["RULE_$ruleName"]?.strength ?: 0.0
                    } ?: 0.0
                    val turnLearnedElo = mp.turn?.let { turnNum ->
                        attributeRatings["TURN_Turno $turnNum"]?.strength
                    } ?: 0.0
                    baseElo + ruleFixedMod + ruleLearnedElo + turnLearnedElo
                }
                val teamRMS = calculateBaseTeamStrength(functionalStrengths)
                val factionFixedMod = extractStrength(mt.teamName)
                val factionLearnedElo = attributeRatings["TEAM_${mt.teamName}"]?.strength ?: 0.0
                val finalTeamStrength = teamRMS + factionFixedMod + factionLearnedElo

                InternalTeamData(
                    teamId = mt.teamName,
                    teamName = mt.teamName,
                    players = teamMembers,
                    score = mt.score.toDouble(),
                    basePlayerElos = basePlayerElos,
                    functionalStrengths = functionalStrengths,
                    teamRMSStrength = teamRMS,
                    factionBonus = factionFixedMod,
                    factionLearnedElo = factionLearnedElo,
                    finalTeamStrength = finalTeamStrength
                )
            }
        } else {
            matchPlayers.map { mp ->
                val baseElo = playerRatings[mp.playerId]?.strength ?: 1200.0
                val ruleFixedMod = mp.playerRules?.sumOf { extractStrength(it) } ?: 0.0
                val ruleLearnedElo = mp.playerRules?.sumOf { ruleName ->
                    attributeRatings["RULE_$ruleName"]?.strength ?: 0.0
                } ?: 0.0
                val turnLearnedElo = mp.turn?.let { turnNum ->
                    attributeRatings["TURN_Turno $turnNum"]?.strength
                } ?: 0.0
                val finalStrength = baseElo + ruleFixedMod + ruleLearnedElo + turnLearnedElo

                InternalTeamData(
                    teamId = mp.playerId,
                    teamName = mp.playerId,
                    players = listOf(mp),
                    score = mp.score?.toDouble() ?: 0.0,
                    basePlayerElos = listOf(baseElo),
                    functionalStrengths = listOf(finalStrength),
                    teamRMSStrength = finalStrength,
                    factionBonus = 0.0,
                    factionLearnedElo = 0.0,
                    finalTeamStrength = finalStrength
                )
            }
        }

        val totalTeams = activeTeams.size

        if (totalTeams <= 1) {
            val unchangedPlayers = matchPlayers.map { mp ->
                playerRatings[mp.playerId] ?: PlayerRating(playerId = mp.playerId, gameId = game.id)
            }
            return Pair(unchangedPlayers, emptyList())
        }

        // 2. Calcular los Residuos Promedio por Equipo frente a sus rivales
        val teamResiduals = MutableList(totalTeams) { 0.0 }

        for (i in 0 until totalTeams) {
            val teamA = activeTeams[i]
            var sumResidual = 0.0
            val rivalsCount = totalTeams - 1

            for (j in 0 until totalTeams) {
                if (i == j) continue
                val teamB = activeTeams[j]
                val outcomeAB = when {
                    teamA.score > teamB.score -> 1.0
                    teamA.score < teamB.score -> 0.0
                    else -> 0.5
                }
                val expectedAB = calculateExpectedOutcome(teamA.finalTeamStrength, teamB.finalTeamStrength)
                sumResidual += (outcomeAB - expectedAB)
            }
            teamResiduals[i] = sumResidual / rivalsCount
        }

        // 3. Actualizar Elo de Jugadores
        val updatedPlayerRatings = mutableListOf<PlayerRating>()

        for (i in 0 until totalTeams) {
            val team = activeTeams[i]
            val teamResidual = teamResiduals[i]

            val meanRealElo = if (team.basePlayerElos.isEmpty()) 1200.0 else team.basePlayerElos.average()
            val safeMeanRealElo = meanRealElo.coerceAtLeast(1.0)

            for (mp in team.players) {
                val currentRating = playerRatings[mp.playerId] ?: PlayerRating(playerId = mp.playerId, gameId = game.id)
                val kPlayer = getKFactor(currentRating.matchesPlayed)

                val safePlayerElo = currentRating.strength.coerceAtLeast(1.0)

                val rawRatio = if (teamResidual >= 0.0) {
                    safeMeanRealElo / safePlayerElo
                } else {
                    safePlayerElo / safeMeanRealElo
                }

                val clampedRatio = rawRatio.coerceIn(0.25, 4.0)
                val playerResidual = teamResidual * clampedRatio

                val playerDelta = kPlayer * playerResidual

                updatedPlayerRatings.add(
                    currentRating.copy(
                        strength = currentRating.strength + playerDelta,
                        matchesPlayed = currentRating.matchesPlayed + 1
                    )
                )
            }
        }

        // 4. Actualizar Atributos (Turnos, Reglas/Roles y Facciones)
        data class AttributeObservation(
            val key: String,
            val type: String,
            val name: String,
            val residual: Double,
            val weight: Double
        )

        val observations = mutableListOf<AttributeObservation>()

        for (i in 0 until totalTeams) {
            val team = activeTeams[i]
            val teamResidual = teamResiduals[i]

            if (isTeamGame) {
                val factionKey = "TEAM_${team.teamName}"
                observations.add(
                    AttributeObservation(
                        key = factionKey,
                        type = "TEAM",
                        name = team.teamName,
                        residual = teamResidual,
                        weight = 1.0
                    )
                )
            }

            for (mp in team.players) {
                val activeAttrsForPlayer = mutableListOf<Pair<String, Pair<String, String>>>()

                mp.turn?.let { turnNum ->
                    val turnName = "Turno $turnNum"
                    activeAttrsForPlayer.add("TURN_$turnName" to ("TURN" to turnName))
                }

                mp.playerRules?.forEach { ruleName ->
                    if (ruleName.isNotBlank()) {
                        activeAttrsForPlayer.add("RULE_$ruleName" to ("RULE" to ruleName))
                    }
                }

                val count = activeAttrsForPlayer.size
                if (count > 0) {
                    val weightPerAttr = 1.0 / count
                    for ((attrKey, typeAndName) in activeAttrsForPlayer) {
                        observations.add(
                            AttributeObservation(
                                key = attrKey,
                                type = typeAndName.first,
                                name = typeAndName.second,
                                residual = teamResidual,
                                weight = weightPerAttr
                            )
                        )
                    }
                }
            }
        }

        val updatedAttributeRatings = mutableListOf<AttributeRating>()
        val groupedObs = observations.groupBy { it.key }

        for ((attrKey, obsList) in groupedObs) {
            val firstObs = obsList.first()
            val totalWeight = obsList.sumOf { it.weight }
            val weightedAvgResidual = if (totalWeight > 0) obsList.sumOf { it.residual * it.weight } / totalWeight else 0.0

            val currentRating = attributeRatings[attrKey] ?: AttributeRating(
                gameId = game.id,
                type = firstObs.type,
                name = firstObs.name
            )

            val kAttr = getKFactor(currentRating.matchesPlayed)
            val attrDelta = kAttr * weightedAvgResidual

            updatedAttributeRatings.add(
                currentRating.copy(
                    strength = currentRating.strength + attrDelta,
                    matchesPlayed = currentRating.matchesPlayed + 1
                )
            )
        }

        return Pair(updatedPlayerRatings, updatedAttributeRatings)
    }
}
