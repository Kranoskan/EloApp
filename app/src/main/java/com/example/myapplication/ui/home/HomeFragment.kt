package com.example.myapplication.ui.home

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.R
import com.example.myapplication.ui.game.Game
import com.example.myapplication.ui.game.Match
import com.example.myapplication.ui.game.MatchWithDetails
import com.example.myapplication.ui.game.MatchWithGame
import com.example.myapplication.ui.player.Player
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class HomeFragment : Fragment() {
    private val viewModel: MatchViewModel by activityViewModels()
    
    private lateinit var rvMatches: RecyclerView
    private lateinit var llCalendarContainer: LinearLayout
    private lateinit var rvCalendarGrid: RecyclerView
    private lateinit var calendarMonthAdapter: CalendarMonthAdapter
    private lateinit var tvMonthYearTitle: TextView
    private lateinit var ibPrevMonth: ImageButton
    private lateinit var ibNextMonth: ImageButton
    private lateinit var tvSelectedDateHeader: TextView
    private lateinit var tvNoMatchesCalendar: TextView
    private lateinit var rvCalendarMatches: RecyclerView
    private lateinit var ibToggleView: ImageButton
    private lateinit var ibFilterMatches: ImageButton
    private lateinit var fabAddMatch: FloatingActionButton

    private lateinit var matchAdapter: MatchAdapter
    private lateinit var calendarMatchAdapter: MatchAdapter

    private var allMatchesWithDetails: List<MatchWithDetails> = emptyList()
    private var filteredMatchesWithDetails: List<MatchWithDetails> = emptyList()
    private var filteredMatchesWithGame: List<MatchWithGame> = emptyList()

    private var availableGames: List<Game> = emptyList()
    private var availablePlayers: List<Player> = emptyList()

    private var selectedFilterGameText: String? = null
    private var selectedFilterPlayerText: String? = null

    private var isCalendarMode = false

    private var selectedYear = Calendar.getInstance().get(Calendar.YEAR)
    private var selectedMonth = Calendar.getInstance().get(Calendar.MONTH)
    private var selectedDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

    private var currentCalendarYear = selectedYear
    private var currentCalendarMonth = selectedMonth

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_home, container, false)
        
        rvMatches = view.findViewById(R.id.rvMatches)
        llCalendarContainer = view.findViewById(R.id.llCalendarContainer)
        rvCalendarGrid = view.findViewById(R.id.rvCalendarGrid)
        tvMonthYearTitle = view.findViewById(R.id.tvMonthYearTitle)
        ibPrevMonth = view.findViewById(R.id.ibPrevMonth)
        ibNextMonth = view.findViewById(R.id.ibNextMonth)
        tvSelectedDateHeader = view.findViewById(R.id.tvSelectedDateHeader)
        tvNoMatchesCalendar = view.findViewById(R.id.tvNoMatchesCalendar)
        rvCalendarMatches = view.findViewById(R.id.rvCalendarMatches)
        ibToggleView = view.findViewById(R.id.ibToggleView)
        ibFilterMatches = view.findViewById(R.id.ibFilterMatches)
        fabAddMatch = view.findViewById(R.id.fabAddMatch)
        
        matchAdapter = MatchAdapter { match -> navigateToDetail(match) }
        calendarMatchAdapter = MatchAdapter { match -> navigateToDetail(match) }
        
        rvMatches.layoutManager = LinearLayoutManager(context)
        rvMatches.adapter = matchAdapter

        rvCalendarMatches.layoutManager = LinearLayoutManager(context)
        rvCalendarMatches.adapter = calendarMatchAdapter

        calendarMonthAdapter = CalendarMonthAdapter { day ->
            if (day.dayOfMonth > 0) {
                selectedYear = day.year
                selectedMonth = day.month
                selectedDay = day.dayOfMonth
                currentCalendarYear = day.year
                currentCalendarMonth = day.month
                refreshCalendarMonth()
                updateCalendarMatches()
            }
        }

        rvCalendarGrid.layoutManager = GridLayoutManager(context, 7)
        rvCalendarGrid.adapter = calendarMonthAdapter

        ibToggleView.setOnClickListener {
            toggleViewMode()
        }

        ibFilterMatches.setOnClickListener {
            showFilterDialog()
        }

        ibPrevMonth.setOnClickListener {
            currentCalendarMonth--
            if (currentCalendarMonth < 0) {
                currentCalendarMonth = 11
                currentCalendarYear--
            }
            refreshCalendarMonth()
        }

        ibNextMonth.setOnClickListener {
            currentCalendarMonth++
            if (currentCalendarMonth > 11) {
                currentCalendarMonth = 0
                currentCalendarYear++
            }
            refreshCalendarMonth()
        }

        viewModel.games.observe(viewLifecycleOwner) { games ->
            availableGames = games
        }

        viewModel.players.observe(viewLifecycleOwner) { players ->
            availablePlayers = players
        }

        viewModel.matchesWithDetails.observe(viewLifecycleOwner) { matchesDetails ->
            allMatchesWithDetails = matchesDetails
            applyFilters()
        }

        fabAddMatch.setOnClickListener {
            navigateToAddMatch()
        }
        
        return view
    }

    private fun showFilterDialog() {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_filter_matches, null)
        val actvFilterGame = dialogView.findViewById<MaterialAutoCompleteTextView>(R.id.actvFilterGame)
        val actvFilterPlayer = dialogView.findViewById<MaterialAutoCompleteTextView>(R.id.actvFilterPlayer)
        val btnApplyFilter = dialogView.findViewById<Button>(R.id.btnApplyFilter)
        val btnClearFilter = dialogView.findViewById<Button>(R.id.btnClearFilter)
        val btnClose = dialogView.findViewById<ImageButton>(R.id.btnClose)

        val gameAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, availableGames.map { it.name })
        actvFilterGame.setAdapter(gameAdapter)
        actvFilterGame.setOnClickListener { actvFilterGame.showDropDown() }

        val playerAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, availablePlayers.map { it.name })
        actvFilterPlayer.setAdapter(playerAdapter)
        actvFilterPlayer.setOnClickListener { actvFilterPlayer.showDropDown() }

        selectedFilterGameText?.let { actvFilterGame.setText(it, false) }
        selectedFilterPlayerText?.let { actvFilterPlayer.setText(it, false) }

        val dialog = AlertDialog.Builder(requireContext(), R.style.Theme_MeepleForce)
            .setView(dialogView)
            .create()

        btnApplyFilter.setOnClickListener {
            selectedFilterGameText = actvFilterGame.text?.toString()?.trim()
            selectedFilterPlayerText = actvFilterPlayer.text?.toString()?.trim()
            applyFilters()
            dialog.dismiss()
        }

        btnClearFilter.setOnClickListener {
            actvFilterGame.setText("", false)
            actvFilterPlayer.setText("", false)
            selectedFilterGameText = null
            selectedFilterPlayerText = null
            applyFilters()
            dialog.dismiss()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun applyFilters() {
        val gameText = selectedFilterGameText?.takeIf { it.isNotBlank() }
        val playerText = selectedFilterPlayerText?.takeIf { it.isNotBlank() }

        filteredMatchesWithDetails = allMatchesWithDetails.filter { matchDetails ->
            val matchesGame = if (gameText != null) {
                val targetGame = availableGames.find { it.name.equals(gameText, ignoreCase = true) }
                if (targetGame != null) {
                    matchDetails.match.gameId == targetGame.id
                } else {
                    matchDetails.game.name.contains(gameText, ignoreCase = true)
                }
            } else true

            val matchesPlayer = if (playerText != null) {
                val targetPlayer = availablePlayers.find { it.name.equals(playerText, ignoreCase = true) }
                if (targetPlayer != null) {
                    matchDetails.players.any { it.playerId == targetPlayer.id }
                } else {
                    val matchingPlayerIds = availablePlayers.filter { it.name.contains(playerText, ignoreCase = true) }.map { it.id }.toSet()
                    matchDetails.players.any { it.playerId in matchingPlayerIds }
                }
            } else true

            matchesGame && matchesPlayer
        }

        filteredMatchesWithGame = filteredMatchesWithDetails.map { MatchWithGame(it.match, it.game) }
        matchAdapter.updateList(filteredMatchesWithGame)

        updateFilterIconState(gameText != null || playerText != null)

        if (isCalendarMode) {
            refreshCalendarMonth()
            updateCalendarMatches()
        }
    }

    private fun updateFilterIconState(isFiltered: Boolean) {
        val context = requireContext()
        val color = if (isFiltered) {
            ContextCompat.getColor(context, R.color.meeple_red_light)
        } else {
            val typedValue = android.util.TypedValue()
            if (context.theme.resolveAttribute(android.R.attr.colorPrimary, typedValue, true)) {
                typedValue.data
            } else {
                ContextCompat.getColor(context, R.color.meeple_blue_light)
            }
        }
        ibFilterMatches.imageTintList = ColorStateList.valueOf(color)
    }

    private fun toggleViewMode() {
        isCalendarMode = !isCalendarMode
        if (isCalendarMode) {
            ibToggleView.setImageResource(R.drawable.ic_list)
            rvMatches.visibility = View.GONE
            llCalendarContainer.visibility = View.VISIBLE
            currentCalendarYear = selectedYear
            currentCalendarMonth = selectedMonth
            refreshCalendarMonth()
            updateCalendarMatches()
        } else {
            ibToggleView.setImageResource(R.drawable.ic_calendar)
            llCalendarContainer.visibility = View.GONE
            rvMatches.visibility = View.VISIBLE
        }
    }

    private fun refreshCalendarMonth() {
        val cal = Calendar.getInstance().apply {
            set(currentCalendarYear, currentCalendarMonth, 1)
        }

        val monthFormat = SimpleDateFormat("MMMM yyyy", Locale("es"))
        tvMonthYearTitle.text = monthFormat.format(cal.time).replaceFirstChar { it.uppercase() }

        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDayOfWeek = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7

        val dayItems = mutableListOf<CalendarDayItem>()

        repeat(firstDayOfWeek) {
            dayItems.add(CalendarDayItem(currentCalendarYear, currentCalendarMonth, 0, false, false))
        }

        for (day in 1..daysInMonth) {
            val hasMatches = filteredMatchesWithGame.any { matchWithGame ->
                isSameDay(matchWithGame.match.date, currentCalendarYear, currentCalendarMonth, day)
            }
            val isSelected = (currentCalendarYear == selectedYear && currentCalendarMonth == selectedMonth && day == selectedDay)
            dayItems.add(CalendarDayItem(currentCalendarYear, currentCalendarMonth, day, hasMatches, isSelected))
        }

        calendarMonthAdapter.submitList(dayItems)
    }

    private fun updateCalendarMatches() {
        val filtered = filteredMatchesWithGame.filter { matchWithGame ->
            isSameDay(matchWithGame.match.date, selectedYear, selectedMonth, selectedDay)
        }
        
        val dateStr = String.format("%02d/%02d/%04d", selectedDay, selectedMonth + 1, selectedYear)
        tvSelectedDateHeader.text = "Partidas del $dateStr"

        calendarMatchAdapter.updateList(filtered)

        if (filtered.isEmpty()) {
            tvNoMatchesCalendar.visibility = View.VISIBLE
            rvCalendarMatches.visibility = View.GONE
        } else {
            tvNoMatchesCalendar.visibility = View.GONE
            rvCalendarMatches.visibility = View.VISIBLE
        }
    }

    private fun isSameDay(timestamp: Long, year: Int, month: Int, dayOfMonth: Int): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        return cal.get(Calendar.YEAR) == year &&
               cal.get(Calendar.MONTH) == month &&
               cal.get(Calendar.DAY_OF_MONTH) == dayOfMonth
    }

    private fun navigateToAddMatch() {
        val fragment = AddMatchFragment()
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

    private fun navigateToDetail(match: Match) {
        val fragment = MatchDetailFragment.newInstance(match.id)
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
}
