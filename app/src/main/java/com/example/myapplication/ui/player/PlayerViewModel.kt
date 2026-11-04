package com.example.myapplication.ui.player

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import com.example.myapplication.ui.game.AppDatabase
import com.example.myapplication.ui.game.AttributeRating
import com.example.myapplication.ui.game.EloCalculator
import com.example.myapplication.ui.game.Game
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class PlayerGameStats(
    val gameId: String,
    val gameName: String,
    val gameImageUri: String? = null,
    val strength: Int = 1200,
    val winProbability: Double = 0.5,
    val matchesPlayed: Int
)

data class PlayerItemStat(
    val wins: Double = 0.0,
    val count: Int = 0
)

data class PlayerGameDetailData(
    val player: Player,
    val game: Game,
    val matchesPlayed: Int,
    val totalWins: Double = 0.0,
    val turnStats: List<Pair<String, PlayerItemStat>> = emptyList(),
    val teamStats: List<Pair<String, PlayerItemStat>> = emptyList(),
    val ruleStats: List<Pair<String, PlayerItemStat>> = emptyList(),
    val expansionStats: List<Pair<String, PlayerItemStat>> = emptyList(),
    val strengthHistory: List<Pair<Int, Double>> = emptyList()
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val playerDao = AppDatabase.getDatabase(application).playerDao()
    private val matchDao = AppDatabase.getDatabase(application).matchDao()
    private val gameDao = AppDatabase.getDatabase(application).gameDao()

    val players = playerDao.getAllPlayers().asLiveData()
    val allRatings = playerDao.getAllRatings().asLiveData()

    val playersWithStrength: LiveData<List<PlayerWithStrength>> = combine(
        playerDao.getAllPlayers(),
        playerDao.getAllRatings()
    ) { players, ratings ->
        players.map { player ->
            val playerRatings = ratings.filter { it.playerId == player.id }
            val avg = if (playerRatings.isEmpty()) 1200.0 else playerRatings.map { it.strength }.average()
            PlayerWithStrength(player, avg)
        }
    }.asLiveData()

    fun getPlayerStats(playerId: String): LiveData<List<PlayerGameStats>> {
        return combine(
            matchDao.getMatchesWithDetailsForPlayer(playerId),
            playerDao.getRatingsForPlayer(playerId)
        ) { matches, ratings ->
            matches.groupBy { it.game.id }.map { (gameId, matchDetailsList) ->
                val rating = ratings.find { it.gameId == gameId }
                
                val winPoints = matchDetailsList.sumOf { detail ->
                    if (detail.match.isTeamGame) {
                        val playerInMatch = detail.players.find { it.playerId == playerId }
                        val playerTeam = detail.teams.find { it.teamName == playerInMatch?.teamName }
                        val teamScores = detail.teams.map { it.score }
                        val maxTeamScore = teamScores.maxOrNull()
                        val minTeamScore = teamScores.minOrNull()
                        
                        if (playerTeam != null && maxTeamScore != null && minTeamScore != null) {
                            if (maxTeamScore == minTeamScore) 0.5 
                            else if (playerTeam.score == maxTeamScore) 1.0 
                            else 0.0
                        } else 0.0
                    } else {
                        val playerScore = detail.players.find { it.playerId == playerId }?.score
                        val playerScores = detail.players.mapNotNull { it.score }
                        val maxPlayerScore = playerScores.maxOrNull()
                        val minPlayerScore = playerScores.minOrNull()
                        
                        if (playerScore != null && maxPlayerScore != null && minPlayerScore != null) {
                            if (maxPlayerScore == minPlayerScore) 0.5 
                            else if (playerScore == maxPlayerScore) 1.0 
                            else 0.0
                        } else 0.0
                    }
                }
                
                val totalMatches = matchDetailsList.size
                val winProb = if (totalMatches > 0) winPoints / totalMatches else 0.0

                PlayerGameStats(
                    gameId = gameId,
                    gameName = matchDetailsList.first().game.name,
                    gameImageUri = matchDetailsList.first().game.imageUri,
                    matchesPlayed = totalMatches,
                    strength = rating?.strength?.toInt() ?: 1200,
                    winProbability = winProb
                )
            }
        }.asLiveData()
    }

    fun getPlayerGameDetail(playerId: String, gameId: String): LiveData<PlayerGameDetailData?> {
        return combine(
            playerDao.getAllPlayers(),
            gameDao.getAllGames(),
            matchDao.getAllMatchesWithDetails()
        ) { players, games, allMatches ->
            val player = players.find { it.id == playerId } ?: return@combine null
            val game = games.find { it.id == gameId } ?: return@combine null

            val gameMatchesAsc = allMatches
                .filter { it.match.gameId == gameId }
                .sortedBy { it.match.date }

            val playerMatches = gameMatchesAsc.filter { details ->
                details.players.any { it.playerId == playerId }
            }

            var totalWins = 0.0

            val turnWinsMap = mutableMapOf<Int, Double>()
            val turnCountMap = mutableMapOf<Int, Int>()

            val teamWinsMap = mutableMapOf<String, Double>()
            val teamCountMap = mutableMapOf<String, Int>()

            val ruleWinsMap = mutableMapOf<String, Double>()
            val ruleCountMap = mutableMapOf<String, Int>()

            val expansionWinsMap = mutableMapOf<String, Double>()
            val expansionCountMap = mutableMapOf<String, Int>()

            playerMatches.forEach { details ->
                val match = details.match
                val teams = details.teams
                val playersInMatch = details.players
                val isTeamGame = match.isTeamGame

                val matchPlayer = playersInMatch.find { it.playerId == playerId } ?: return@forEach

                val outcome: Double = if (isTeamGame && teams.isNotEmpty()) {
                    val playerTeam = teams.find { it.teamName == matchPlayer.teamName }
                    val teamScores = teams.map { it.score }
                    val maxTeamScore = teamScores.maxOrNull() ?: 0
                    val countMax = teamScores.count { it == maxTeamScore }

                    if (playerTeam != null && playerTeam.score == maxTeamScore) {
                        if (countMax > 1) 0.5 else 1.0
                    } else 0.0
                } else {
                    val playerScores = playersInMatch.mapNotNull { it.score }
                    val maxPlayerScore = playerScores.maxOrNull() ?: 0
                    val countMax = playerScores.count { it == maxPlayerScore }

                    if (matchPlayer.score != null && matchPlayer.score == maxPlayerScore) {
                        if (countMax > 1) 0.5 else 1.0
                    } else 0.0
                }

                totalWins += outcome

                matchPlayer.turn?.let { turn ->
                    turnWinsMap[turn] = (turnWinsMap[turn] ?: 0.0) + outcome
                    turnCountMap[turn] = (turnCountMap[turn] ?: 0) + 1
                }

                if (!matchPlayer.teamName.isNullOrBlank()) {
                    val tName = matchPlayer.teamName
                    teamWinsMap[tName] = (teamWinsMap[tName] ?: 0.0) + outcome
                    teamCountMap[tName] = (teamCountMap[tName] ?: 0) + 1
                }

                matchPlayer.playerRules?.forEach { rule ->
                    if (rule.isNotBlank()) {
                        ruleWinsMap[rule] = (ruleWinsMap[rule] ?: 0.0) + outcome
                        ruleCountMap[rule] = (ruleCountMap[rule] ?: 0) + 1
                    }
                }

                details.match.usedExpansions?.forEach { exp ->
                    if (exp.isNotBlank()) {
                        expansionWinsMap[exp] = (expansionWinsMap[exp] ?: 0.0) + outcome
                        expansionCountMap[exp] = (expansionCountMap[exp] ?: 0) + 1
                    }
                }
            }

            val turnStats = turnCountMap.entries
                .sortedBy { it.key }
                .map { "Turno ${it.key}" to PlayerItemStat(turnWinsMap[it.key] ?: 0.0, it.value) }

            val teamStats = teamCountMap.entries
                .sortedByDescending { it.value }
                .map { it.key to PlayerItemStat(teamWinsMap[it.key] ?: 0.0, it.value) }

            val ruleStats = ruleCountMap.entries
                .sortedByDescending { it.value }
                .map { it.key to PlayerItemStat(ruleWinsMap[it.key] ?: 0.0, it.value) }

            val expansionStats = expansionCountMap.entries
                .sortedByDescending { it.value }
                .map { it.key to PlayerItemStat(expansionWinsMap[it.key] ?: 0.0, it.value) }

            val playerRatingsMap = mutableMapOf<String, PlayerRating>()
            val attributeRatingsMap = mutableMapOf<String, AttributeRating>()
            val playerMatchCountMap = mutableMapOf<String, Int>()

            val strengthHistory = mutableListOf<Pair<Int, Double>>()

            for (matchDetails in gameMatchesAsc) {
                val matchPlayers = matchDetails.players
                val matchTeams = matchDetails.teams

                val currentRelevantPlayerRatings = matchPlayers.associate { mp ->
                    mp.playerId to (playerRatingsMap[mp.playerId] ?: PlayerRating(playerId = mp.playerId, gameId = gameId))
                }

                val currentRelevantAttributeRatings = mutableMapOf<String, AttributeRating>()

                matchPlayers.mapNotNull { it.turn }.distinct().forEach { turnNum ->
                    val attrKey = "TURN_Turno $turnNum"
                    attributeRatingsMap[attrKey]?.let { currentRelevantAttributeRatings[attrKey] = it }
                }
                matchPlayers.flatMap { it.playerRules ?: emptyList() }.distinct().forEach { ruleName ->
                    val attrKey = "RULE_$ruleName"
                    attributeRatingsMap[attrKey]?.let { currentRelevantAttributeRatings[attrKey] = it }
                }
                matchTeams.forEach { mt ->
                    val attrKey = "TEAM_${mt.teamName}"
                    attributeRatingsMap[attrKey]?.let { currentRelevantAttributeRatings[attrKey] = it }
                }

                val (updatedPlayerRatings, updatedAttributeRatings) = EloCalculator.calculateEloChanges(
                    game,
                    matchTeams,
                    matchPlayers,
                    currentRelevantPlayerRatings,
                    currentRelevantAttributeRatings
                )

                updatedPlayerRatings.forEach { rating ->
                    playerRatingsMap[rating.playerId] = rating
                    val count = (playerMatchCountMap[rating.playerId] ?: 0) + 1
                    playerMatchCountMap[rating.playerId] = count
                    if (rating.playerId == playerId) {
                        strengthHistory.add(Pair(count, rating.strength))
                    }
                }

                updatedAttributeRatings.forEach { attr ->
                    attributeRatingsMap["${attr.type}_${attr.name}"] = attr
                }
            }

            PlayerGameDetailData(
                player = player,
                game = game,
                matchesPlayed = playerMatches.size,
                totalWins = totalWins,
                turnStats = turnStats,
                teamStats = teamStats,
                ruleStats = ruleStats,
                expansionStats = expansionStats,
                strengthHistory = strengthHistory
            )
        }.asLiveData()
    }

    fun getGlobalAverageStrength(playerId: String): LiveData<Double> {
        return getPlayerStats(playerId).map { stats ->
            if (stats.isEmpty()) 0.0 else stats.map { it.strength.toDouble() }.average()
        }
    }

    fun addPlayer(player: Player) {
        viewModelScope.launch {
            playerDao.insertPlayer(player)
        }
    }

    fun updatePlayer(player: Player) {
        viewModelScope.launch {
            playerDao.updatePlayer(player)
        }
    }

    fun deletePlayer(player: Player) {
        viewModelScope.launch {
            playerDao.deleteRatingsForPlayer(player.id)
            playerDao.deletePlayer(player)
        }
    }
}
