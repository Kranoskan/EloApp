package com.example.myapplication.ui.game

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.myapplication.R
import com.example.myapplication.ui.player.PlayerGameDetailFragment
import com.example.myapplication.util.FileUtils
import java.util.Locale

data class ItemStat(
    val wins: Double = 0.0,
    val matchesPlayed: Int = 0
)

data class GameStatsData(
    val turnStats: Map<Int, ItemStat> = emptyMap(),
    val teamStats: Map<String, ItemStat> = emptyMap(),
    val ruleStats: Map<String, ItemStat> = emptyMap(),
    val expansionStats: Map<String, ItemStat> = emptyMap(),
    val playerStats: Map<String, ItemStat> = emptyMap()
)

class GameDetailFragment : Fragment() {

    private val viewModel: GamesViewModel by activityViewModels()
    private lateinit var currentGame: Game

    // Estado local para combinar LiveDatas
    private var currentAttributes: List<AttributeRating> = emptyList()
    private var currentPlayersWithRating: List<PlayerWithGameRating> = emptyList()
    private var currentMatches: List<MatchWithDetails> = emptyList()

    // Vistas globales del fragmento
    private lateinit var tvTitle: TextView
    private lateinit var ivImage: ImageView
    private lateinit var tvMaxPlayers: TextView
    private lateinit var tvTotalMatches: TextView
    private lateinit var llTurnsContainer: LinearLayout
    private lateinit var tvTurnsHeader: TextView
    private lateinit var llTeamsContainer: LinearLayout
    private lateinit var tvTeamsHeader: TextView
    private lateinit var llRulesContainer: LinearLayout
    private lateinit var tvRulesHeader: TextView
    private lateinit var llExpansionsContainer: LinearLayout
    private lateinit var tvExpansionsHeader: TextView
    private lateinit var llPlayersContainer: LinearLayout
    private lateinit var tvPlayersHeader: TextView

    // Contratos de galería para cambiar la foto desde el detalle
    private val changeImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            val savedUri = FileUtils.saveImageToInternalStorage(requireContext(), it)
            val updatedGame = currentGame.copy(imageUri = (savedUri ?: it).toString())
            updateAndRefresh(updatedGame)
        }
    }

    companion object {
        private const val ARG_GAME = "arg_game"

        fun newInstance(game: Game): GameDetailFragment {
            val fragment = GameDetailFragment()
            val args = Bundle()
            args.putParcelable(ARG_GAME, game)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_game_detail, container, false)

        // Recuperar el juego inicial enviado por argumento
        currentGame = arguments?.getParcelable<Game>(ARG_GAME) ?: return view

        // Vincular vistas
        tvTitle = view.findViewById(R.id.tvGameTitleDetail)
        ivImage = view.findViewById(R.id.ivGameDetailImage)
        tvMaxPlayers = view.findViewById(R.id.tvMaxPlayersDetail)
        tvTotalMatches = view.findViewById(R.id.tvTotalMatchesDetail)
        llTurnsContainer = view.findViewById(R.id.llTurnsContainer)
        tvTurnsHeader = view.findViewById(R.id.tvTurnsHeader)
        llTeamsContainer = view.findViewById(R.id.llTeamsContainer)
        tvTeamsHeader = view.findViewById(R.id.tvTeamsHeader)
        llRulesContainer = view.findViewById(R.id.llRulesContainer)
        tvRulesHeader = view.findViewById(R.id.tvRulesHeader)
        llExpansionsContainer = view.findViewById(R.id.llExpansionsContainer)
        tvExpansionsHeader = view.findViewById(R.id.tvExpansionsHeader)
        llPlayersContainer = view.findViewById(R.id.llPlayersContainer)
        tvPlayersHeader = view.findViewById(R.id.tvPlayersHeader)

        setupListeners(view)

        viewModel.getAttributesForGame(currentGame.id).observe(viewLifecycleOwner) { ratings ->
            currentAttributes = ratings
            refreshUI()
        }

        viewModel.getPlayersWithRatingForGame(currentGame.id).observe(viewLifecycleOwner) { playersWithRating ->
            currentPlayersWithRating = playersWithRating
            refreshUI()
        }

        viewModel.getMatchesWithDetailsForGame(currentGame.id).observe(viewLifecycleOwner) { matches ->
            currentMatches = matches
            refreshUI()
        }

        observeMatchCount()

        return view
    }

    private fun refreshUI() {
        val statsData = calculateGameStats(currentMatches)
        renderGameData(currentGame, currentAttributes, statsData)
        renderPlayers(currentPlayersWithRating, statsData)
    }

    private fun observeMatchCount() {
        viewModel.getMatchCountForGame(currentGame.id).observe(viewLifecycleOwner) { count ->
            tvTotalMatches.text = "Total Partidas: $count"
        }
    }

    private fun renderPlayers(
        playersWithRating: List<PlayerWithGameRating>,
        stats: GameStatsData
    ) {
        tvPlayersHeader.visibility = View.VISIBLE
        llPlayersContainer.removeAllViews()
        val sortedList = playersWithRating.sortedByDescending { it.strength }
        if (sortedList.isNotEmpty()) {
            sortedList.forEachIndexed { index, (player, strength) ->
                val rankIcon = when (index) {
                    0 -> "🥇"
                    1 -> "🥈"
                    2 -> "🥉"
                    else -> "${index + 1}º"
                }
                val pStat = stats.playerStats[player.id] ?: ItemStat()
                addInfoItem(
                    container = llPlayersContainer,
                    title = player.name,
                    icon = rankIcon,
                    isDeletable = false,
                    strength = strength,
                    wins = pStat.wins,
                    matchesPlayed = pStat.matchesPlayed,
                    showStat = true,
                    onClick = {
                        val fragment = PlayerGameDetailFragment.newInstance(player.id, currentGame.id)
                        parentFragmentManager.beginTransaction()
                            .setCustomAnimations(
                                R.anim.slide_in_right,
                                R.anim.slide_out_left,
                                R.anim.slide_in_left,
                                R.anim.slide_out_right
                            )
                            .replace(R.id.fragment_container, fragment)
                            .addToBackStack(null)
                            .commit()
                    }
                )
            }
        } else {
            addPlaceholderItem(llPlayersContainer, "Sin jugadores registrados en este juego.")
        }
    }

    private fun setupListeners(view: View) {
        // 1. Cambiar imagen al pulsar sobre ella
        ivImage.setOnClickListener {
            changeImageLauncher.launch("image/*")
        }

        // 2. Modificar número máximo de jugadores y turnos al pulsar sobre la loseta de jugadores
        tvMaxPlayers.setOnClickListener {
            showEditPlayersAndTurnsDialog()
        }

        // 3. Modificar Equipos al mantener pulsado o hacer click en el encabezado
        tvTeamsHeader.setOnClickListener {
            showAddElementDialog("Equipo") { newTeam ->
                val currentTeams = currentGame.teams?.toMutableList() ?: mutableListOf()
                currentTeams.add(newTeam)
                updateAndRefresh(currentGame.copy(teams = currentTeams))
            }
        }

        // 4. Modificar Reglas al hacer click en su encabezado
        tvRulesHeader.setOnClickListener {
            showAddElementDialog("Regla Especial") { newRule ->
                val currentRules = currentGame.specialRules?.toMutableList() ?: mutableListOf()
                currentRules.add(newRule)
                updateAndRefresh(currentGame.copy(specialRules = currentRules))
            }
        }

        // 5. Modificar Expansiones al hacer click en su encabezado
        tvExpansionsHeader.setOnClickListener {
            showAddElementDialog("Expansión/Mapa") { newExpansion ->
                val currentExpansions = currentGame.expansions?.toMutableList() ?: mutableListOf()
                currentExpansions.add(newExpansion)
                updateAndRefresh(currentGame.copy(expansions = currentExpansions))
            }
        }

        view.findViewById<ImageButton>(R.id.btnClose)?.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        // 6. Eliminar juego
        view.findViewById<Button>(R.id.btnDeleteGame)?.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Eliminar Juego")
                .setMessage("¿Estás seguro de que quieres eliminar '${currentGame.name}'? Esto borrará también todas sus partidas.")
                .setPositiveButton("Eliminar") { _, _ ->
                    viewModel.deleteGame(currentGame)
                    parentFragmentManager.popBackStack()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun renderGameData(
        game: Game,
        attributeRatings: List<AttributeRating> = emptyList(),
        stats: GameStatsData = GameStatsData()
    ) {
        tvTitle.text = game.name

        val portableUri = FileUtils.getPortableUri(requireContext(), game.imageUri)
        if (portableUri != null) {
            try {
                ivImage.setImageURI(portableUri)
                ivImage.colorFilter = null
                ivImage.setPadding(0, 0, 0, 0)
            } catch (e: SecurityException) {
                ivImage.setImageResource(R.drawable.ic_meeple)
            }
        } else {
            ivImage.setImageResource(R.drawable.ic_meeple)
        }

        val maxPlayersText = game.maxPlayers?.toString() ?: "Sin especificar"
        tvMaxPlayers.text = "Máx. Jugadores: $maxPlayersText (Toca para editar)"

        llTurnsContainer.removeAllViews()
        llTeamsContainer.removeAllViews()
        llRulesContainer.removeAllViews()
        llExpansionsContainer.removeAllViews()

        // 1. Render de Turnos con la nueva UI
        val lastTurn = game.lastTurn ?: 0
        tvTurnsHeader.visibility = View.VISIBLE
        if (lastTurn > 0) {
            for (i in 1..lastTurn) {
                val turnName = "Turno $i"
                val rating = attributeRatings.find { it.type == "TURN" && it.name == turnName }?.strength ?: 0.0
                val tStat = stats.turnStats[i] ?: ItemStat()
                addInfoItem(
                    container = llTurnsContainer,
                    title = turnName,
                    icon = "🎲",
                    isDeletable = false,
                    strength = rating,
                    wins = tStat.wins,
                    matchesPlayed = tStat.matchesPlayed
                ) {}
            }
        } else {
            addPlaceholderItem(llTurnsContainer, "Sin límites de turnos especificados.")
        }

        // 2. Render de Facciones / Equipos
        tvTeamsHeader.visibility = View.VISIBLE
        val teams = game.teams ?: emptyList()
        if (teams.isNotEmpty()) {
            teams.forEach { teamName ->
                val rating = attributeRatings.find { it.type == "TEAM" && it.name == teamName }?.strength ?: 0.0
                val tmStat = stats.teamStats[teamName] ?: ItemStat()
                addInfoItem(
                    container = llTeamsContainer,
                    title = teamName,
                    icon = "👥",
                    isDeletable = true,
                    strength = rating,
                    wins = tmStat.wins,
                    matchesPlayed = tmStat.matchesPlayed
                ) {
                    val updatedTeams = teams.toMutableList().apply { remove(teamName) }
                    updateAndRefresh(currentGame.copy(teams = if (updatedTeams.isEmpty()) null else updatedTeams))
                }
            }
        } else {
            addPlaceholderItem(llTeamsContainer, "No hay equipos. (Pulsa el encabezado para añadir)")
        }

        // 3. Render de Reglas Especiales
        tvRulesHeader.visibility = View.VISIBLE
        val rules = game.specialRules ?: emptyList()
        if (rules.isNotEmpty()) {
            rules.forEach { rule ->
                val rating = attributeRatings.find { it.type == "RULE" && it.name == rule }?.strength ?: 0.0
                val rStat = stats.ruleStats[rule] ?: ItemStat()
                addInfoItem(
                    container = llRulesContainer,
                    title = rule,
                    icon = "📜",
                    isDeletable = true,
                    strength = rating,
                    wins = rStat.wins,
                    matchesPlayed = rStat.matchesPlayed
                ) {
                    val updatedRules = rules.toMutableList().apply { remove(rule) }
                    updateAndRefresh(currentGame.copy(specialRules = if (updatedRules.isEmpty()) null else updatedRules))
                }
            }
        } else {
            addPlaceholderItem(llRulesContainer, "Sin reglas asimetricas ni roles. (Pulsa el encabezado para añadir)")
        }

        // 4. Render de Expansiones y Mapas
        tvExpansionsHeader.visibility = View.VISIBLE
        val expansions = game.expansions ?: emptyList()
        if (expansions.isNotEmpty()) {
            expansions.forEach { expansion ->
                val eStat = stats.expansionStats[expansion] ?: ItemStat()
                addInfoItem(
                    container = llExpansionsContainer,
                    title = expansion,
                    icon = "🗺️",
                    isDeletable = true,
                    strength = 0.0,
                    wins = eStat.wins,
                    matchesPlayed = eStat.matchesPlayed
                ) {
                    val updatedExpansions = expansions.toMutableList().apply { remove(expansion) }
                    updateAndRefresh(currentGame.copy(expansions = if (updatedExpansions.isEmpty()) null else updatedExpansions))
                }
            }
        } else {
            addPlaceholderItem(llExpansionsContainer, "Sin expansiones ni mapas. (Pulsa el encabezado para añadir)")
        }
    }

    // Encapsula la actualización del ViewModel y refresca la UI actual
    private fun updateAndRefresh(updatedGame: Game) {
        currentGame = updatedGame
        viewModel.updateGame(updatedGame)
        viewModel.getAttributesForGame(updatedGame.id).observe(viewLifecycleOwner) { ratings ->
            currentAttributes = ratings
            refreshUI()
        }
        Toast.makeText(context, "Componentes actualizados en el tablero", Toast.LENGTH_SHORT).show()
    }

    private fun addInfoItem(
        container: LinearLayout,
        title: String,
        icon: String,
        isDeletable: Boolean,
        strength: Double = 0.0,
        wins: Double = 0.0,
        matchesPlayed: Int = 0,
        showStat: Boolean = true,
        onClick: (() -> Unit)? = null,
        onDeleted: () -> Unit = {}
    ) {
        val itemView = LayoutInflater.from(context).inflate(R.layout.item_detail_token, container, false)

        val tvIcon = itemView.findViewById<TextView>(R.id.tvTokenIcon)
        val tvName = itemView.findViewById<TextView>(R.id.tvTokenName)
        val tvStat = itemView.findViewById<TextView>(R.id.tvTokenStat)
        val btnDelete = itemView.findViewById<TextView>(R.id.btnDeleteToken)

        tvIcon.text = icon
        tvName.text = title

        if (showStat) {
            val extraStrength = extractStrength(title)
            val totalStrength = (strength + extraStrength).toInt()
            val winsFormatted = formatWins(wins)
            tvStat.text = "Fuerza $totalStrength ($winsFormatted/$matchesPlayed)"
            tvStat.visibility = View.VISIBLE
        } else {
            tvStat.visibility = View.GONE
        }

        if (isDeletable) {
            btnDelete.visibility = View.VISIBLE
            btnDelete.setOnClickListener {
                AlertDialog.Builder(requireContext())
                    .setTitle("Eliminar Componente")
                    .setMessage("¿Quieres retirar esto de la partida?")
                    .setPositiveButton("Sí") { _, _ -> onDeleted() }
                    .setNegativeButton("No", null)
                    .show()
            }
        } else {
            btnDelete.visibility = View.GONE
        }

        if (onClick != null) {
            itemView.isClickable = true
            itemView.isFocusable = true
            val typedArray = context?.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            itemView.foreground = typedArray?.getDrawable(0)
            typedArray?.recycle()
            itemView.setOnClickListener { onClick() }
        }

        container.addView(itemView)
    }

    private fun formatWins(wins: Double): String {
        val rounded = Math.round(wins * 2) / 2.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }

    private fun calculateGameStats(matches: List<MatchWithDetails>): GameStatsData {
        val turnWins = mutableMapOf<Int, Double>()
        val turnPlayed = mutableMapOf<Int, Int>()

        val teamWins = mutableMapOf<String, Double>()
        val teamPlayed = mutableMapOf<String, Int>()

        val ruleWins = mutableMapOf<String, Double>()
        val rulePlayed = mutableMapOf<String, Int>()

        val expWins = mutableMapOf<String, Double>()
        val expPlayed = mutableMapOf<String, Int>()

        val playerWins = mutableMapOf<String, Double>()
        val playerPlayed = mutableMapOf<String, Int>()

        for (details in matches) {
            val match = details.match
            val teams = details.teams
            val players = details.players
            val isTeamGame = match.isTeamGame

            val teamOutcomeMap = mutableMapOf<String, Double>()
            val playerOutcomeMap = mutableMapOf<String, Double>()

            var topMatchOutcome = 0.0

            if (isTeamGame && teams.isNotEmpty()) {
                val teamScores = teams.map { it.score }
                val maxScore = teamScores.maxOrNull() ?: 0
                val countMax = teamScores.count { it == maxScore }
                topMatchOutcome = if (countMax > 1) 0.5 else 1.0

                teams.forEach { mt ->
                    val outcome = if (mt.score == maxScore) topMatchOutcome else 0.0
                    teamOutcomeMap[mt.teamName] = outcome
                }

                players.forEach { mp ->
                    val tOutcome = mp.teamName?.let { teamOutcomeMap[it] } ?: 0.0
                    playerOutcomeMap[mp.playerId] = tOutcome
                }
            } else {
                val playerScores = players.mapNotNull { it.score }
                if (playerScores.isNotEmpty()) {
                    val maxScore = playerScores.maxOrNull() ?: 0
                    val countMax = playerScores.count { it == maxScore }
                    topMatchOutcome = if (countMax > 1) 0.5 else 1.0

                    players.forEach { mp ->
                        if (mp.score != null) {
                            val outcome = if (mp.score == maxScore) topMatchOutcome else 0.0
                            playerOutcomeMap[mp.playerId] = outcome
                            if (!mp.teamName.isNullOrBlank()) {
                                teamOutcomeMap[mp.teamName] = outcome
                            }
                        }
                    }
                }
            }

            // 1. Jugadores
            players.forEach { mp ->
                val outcome = playerOutcomeMap[mp.playerId] ?: 0.0
                playerWins[mp.playerId] = (playerWins[mp.playerId] ?: 0.0) + outcome
                playerPlayed[mp.playerId] = (playerPlayed[mp.playerId] ?: 0) + 1
            }

            // 2. Equipos
            if (isTeamGame) {
                teams.forEach { mt ->
                    val outcome = teamOutcomeMap[mt.teamName] ?: 0.0
                    teamWins[mt.teamName] = (teamWins[mt.teamName] ?: 0.0) + outcome
                    teamPlayed[mt.teamName] = (teamPlayed[mt.teamName] ?: 0) + 1
                }
            } else {
                val distinctTeams = players.mapNotNull { it.teamName }.filter { it.isNotBlank() }.distinct()
                distinctTeams.forEach { tName ->
                    val teamPlayers = players.filter { it.teamName == tName }
                    val avgOutcome = if (teamPlayers.isNotEmpty()) {
                        teamPlayers.map { playerOutcomeMap[it.playerId] ?: 0.0 }.average()
                    } else 0.0
                    teamWins[tName] = (teamWins[tName] ?: 0.0) + avgOutcome
                    teamPlayed[tName] = (teamPlayed[tName] ?: 0) + 1
                }
            }

            // 3. Turnos
            val turnsInMatch = players.mapNotNull { it.turn }.distinct()
            turnsInMatch.forEach { turnNum ->
                val turnPlayers = players.filter { it.turn == turnNum }
                val avgOutcome = if (turnPlayers.isNotEmpty()) {
                    turnPlayers.map { playerOutcomeMap[it.playerId] ?: 0.0 }.average()
                } else 0.0
                turnWins[turnNum] = (turnWins[turnNum] ?: 0.0) + avgOutcome
                turnPlayed[turnNum] = (turnPlayed[turnNum] ?: 0) + 1
            }

            // 4. Reglas Especiales
            val rulesInMatch = players.flatMap { it.playerRules ?: emptyList() }.filter { it.isNotBlank() }.distinct()
            rulesInMatch.forEach { ruleName ->
                val rulePlayers = players.filter { it.playerRules?.contains(ruleName) == true }
                val avgOutcome = if (rulePlayers.isNotEmpty()) {
                    rulePlayers.map { playerOutcomeMap[it.playerId] ?: 0.0 }.average()
                } else 0.0
                ruleWins[ruleName] = (ruleWins[ruleName] ?: 0.0) + avgOutcome
                rulePlayed[ruleName] = (rulePlayed[ruleName] ?: 0) + 1
            }

            // 5. Expansiones y Mapas
            val expInMatch = match.usedExpansions?.filter { it.isNotBlank() }?.distinct() ?: emptyList()
            expInMatch.forEach { expName ->
                expWins[expName] = (expWins[expName] ?: 0.0) + topMatchOutcome
                expPlayed[expName] = (expPlayed[expName] ?: 0) + 1
            }
        }

        val turnStats = turnPlayed.keys.associateWith { tNum ->
            ItemStat(turnWins[tNum] ?: 0.0, turnPlayed[tNum] ?: 0)
        }

        val teamStats = teamPlayed.keys.associateWith { tName ->
            ItemStat(teamWins[tName] ?: 0.0, teamPlayed[tName] ?: 0)
        }

        val ruleStats = rulePlayed.keys.associateWith { rName ->
            ItemStat(ruleWins[rName] ?: 0.0, rulePlayed[rName] ?: 0)
        }

        val expansionStats = expPlayed.keys.associateWith { eName ->
            ItemStat(expWins[eName] ?: 0.0, expPlayed[eName] ?: 0)
        }

        val playerStats = playerPlayed.keys.associateWith { pId ->
            ItemStat(playerWins[pId] ?: 0.0, playerPlayed[pId] ?: 0)
        }

        return GameStatsData(
            turnStats = turnStats,
            teamStats = teamStats,
            ruleStats = ruleStats,
            expansionStats = expansionStats,
            playerStats = playerStats
        )
    }

    // Diálogo dinámico para añadir texto (Reglas/Equipos)
    private fun showAddElementDialog(elementName: String, onElementAdded: (String) -> Unit) {
        val input = EditText(requireContext()).apply {
            hint = "Escribe el nombre del/de la $elementName"
            setSingleLine()
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Añadir $elementName")
            .setView(input)
            .setPositiveButton("Añadir") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) onElementAdded(text)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // Diálogo dinámico para editar jugadores y turnos máximos
    private fun showEditPlayersAndTurnsDialog() {
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 20)
        }
        val etPlayers = EditText(context).apply {
            hint = "Número máximo de jugadores"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(currentGame.maxPlayers?.toString() ?: "")
        }
        val etTurns = EditText(context).apply {
            hint = "Último turno posible"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(currentGame.lastTurn?.toString() ?: "")
        }
        layout.addView(etPlayers)
        layout.addView(etTurns)

        AlertDialog.Builder(requireContext())
            .setTitle("Editar Parámetros de Partida")
            .setView(layout)
            .setPositiveButton("Guardar") { _, _ ->
                val updatedGame = currentGame.copy(
                    maxPlayers = etPlayers.text.toString().toIntOrNull(),
                    lastTurn = etTurns.text.toString().toIntOrNull()
                )
                updateAndRefresh(updatedGame)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun addPlaceholderItem(container: LinearLayout, text: String) {
        val textView = TextView(context).apply {
            this.text = text
            this.textSize = 14f
            this.setPadding(24, 16, 24, 16)
            val typedArray = context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary))
            setTextColor(typedArray.getColor(0, resources.getColor(android.R.color.darker_gray, null)))
            typedArray.recycle()
        }
        container.addView(textView)
    }

    private fun extractStrength(text: String): Double {
        val regex = Regex("""\(([+-]?\d+)\)""")
        val match = regex.find(text)
        return match?.groupValues?.get(1)?.toDouble() ?: 0.0
    }
}
