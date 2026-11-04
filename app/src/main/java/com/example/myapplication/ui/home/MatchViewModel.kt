package com.example.myapplication.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.example.myapplication.ui.game.*
import com.example.myapplication.ui.player.PlayerRating
import kotlinx.coroutines.launch

class MatchViewModel(application: Application) : AndroidViewModel(application) {
    private val matchDao = AppDatabase.getDatabase(application).matchDao()
    private val gameDao = AppDatabase.getDatabase(application).gameDao()
    private val playerDao = AppDatabase.getDatabase(application).playerDao()

    val matches = matchDao.getAllMatchesWithGame().asLiveData()
    val matchesWithDetails = matchDao.getAllMatchesWithDetails().asLiveData()
    val games = gameDao.getAllGames().asLiveData()
    val players = playerDao.getAllPlayers().asLiveData()

    fun addMatch(match: Match, teams: List<MatchTeam>, players: List<MatchPlayer>) {
        viewModelScope.launch {
            // Eliminar detalles antiguos si es una edición
            matchDao.deleteTeamsForMatch(match.id)
            matchDao.deletePlayersForMatch(match.id)

            // 1. Insertar la partida y sus detalles
            matchDao.insertMatch(match)
            teams.forEach { matchDao.insertMatchTeam(it) }
            players.forEach { matchDao.insertMatchPlayer(it) }

            // 2. Recalcular y actualizar Elo para este juego usando la secuencia cronológica
            recalculateRatingsForGame(match.gameId)
        }
    }

    suspend fun getMatchWithDetails(matchId: String): MatchWithDetails {
        return matchDao.getMatchWithDetails(matchId)
    }

    fun deleteMatch(match: Match) {
        viewModelScope.launch {
            matchDao.deleteTeamsForMatch(match.id)
            matchDao.deletePlayersForMatch(match.id)
            matchDao.deleteMatch(match)

            // Recalcular ratings tras eliminar la partida
            recalculateRatingsForGame(match.gameId)
        }
    }

    private suspend fun recalculateRatingsForGame(gameId: String) {
        val game = gameDao.getGameById(gameId) ?: return
        val allMatchesForGame = matchDao.getAllMatchesWithDetailsAsc().filter { it.match.gameId == gameId }

        playerDao.deleteRatingsForGame(gameId)
        gameDao.deleteAttributesForGame(gameId)

        val playerRatingsMap = mutableMapOf<String, PlayerRating>() // Key: playerId
        val attributeRatingsMap = mutableMapOf<String, AttributeRating>() // Key: type_name

        for (matchDetails in allMatchesForGame) {
            val players = matchDetails.players
            val teams = matchDetails.teams

            val currentRelevantPlayerRatings = players.associate { mp ->
                mp.playerId to (playerRatingsMap[mp.playerId] ?: PlayerRating(playerId = mp.playerId, gameId = gameId))
            }

            val currentRelevantAttributeRatings = mutableMapOf<String, AttributeRating>()

            players.mapNotNull { it.turn }.distinct().forEach { turnNum ->
                val attrKey = "TURN_Turno $turnNum"
                attributeRatingsMap[attrKey]?.let { currentRelevantAttributeRatings[attrKey] = it }
            }
            players.flatMap { it.playerRules ?: emptyList() }.distinct().forEach { ruleName ->
                val attrKey = "RULE_$ruleName"
                attributeRatingsMap[attrKey]?.let { currentRelevantAttributeRatings[attrKey] = it }
            }
            teams.forEach { mt ->
                val attrKey = "TEAM_${mt.teamName}"
                attributeRatingsMap[attrKey]?.let { currentRelevantAttributeRatings[attrKey] = it }
            }

            val (updatedPlayerRatings, updatedAttributeRatings) = EloCalculator.calculateEloChanges(
                game,
                teams,
                players,
                currentRelevantPlayerRatings,
                currentRelevantAttributeRatings
            )

            updatedPlayerRatings.forEach { rating ->
                playerRatingsMap[rating.playerId] = rating
            }
            updatedAttributeRatings.forEach { attr ->
                val attrKey = "${attr.type}_${attr.name}"
                attributeRatingsMap[attrKey] = attr
            }
        }

        playerDao.insertRatings(playerRatingsMap.values.toList())
        gameDao.insertAttributeRatings(attributeRatingsMap.values.toList())
    }
}
