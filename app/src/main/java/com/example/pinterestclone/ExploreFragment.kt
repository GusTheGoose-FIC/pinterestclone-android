package com.example.pinterestclone

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.example.pinterestclone.adapters.PinAdapter
import com.example.pinterestclone.data.MobileApi
import com.example.pinterestclone.databinding.FragmentHomeBinding
import com.example.pinterestclone.models.Pin
import com.example.pinterestclone.models.isBlockedPublication
import com.google.android.material.chip.Chip

class ExploreFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val allPins = mutableListOf<Pin>()
    private val pinList = mutableListOf<Pin>()
    private lateinit var adapter: PinAdapter
    private var currentQuery: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentHomeBinding.inflate(inflater, container, false)

        setupRecyclerView()
        setupChips()
        loadPins()
        setupSearch()

        return binding.root
    }

    private fun setupRecyclerView() {

        adapter = PinAdapter(pinList)
        binding.recyclerPins.adapter = adapter

        val manager = StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL)
        manager.gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
        binding.recyclerPins.layoutManager = manager

        // Espaciado limpio tipo Pinterest
        binding.recyclerPins.setPadding(12, 12, 12, 12)
        binding.recyclerPins.clipToPadding = false
        binding.recyclerPins.itemAnimator = null
    }

    private fun setupChips() {
        binding.chipGroup.setOnCheckedStateChangeListener { group, checkedIds ->
            val chipId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val chip = group.findViewById<Chip>(chipId)
            val text = chip.text?.toString().orEmpty()
            if (text.isNotEmpty()) {
                binding.searchBar.setText(text)
                binding.searchBar.setSelection(text.length)
            }
        }
    }

    private fun setupSearch() {
        binding.searchBar.addTextChangedListener { editable ->
            val query = editable?.toString().orEmpty()
            if (query == currentQuery) return@addTextChangedListener

            currentQuery = query
            applyFilter(currentQuery)
        }
    }

    private fun loadPins() {
        MobileApi.fetchPins(
            limit = 200,
            onSuccess = { pins ->
                allPins.clear()
                allPins.addAll(pins.filterNot { it.isBlockedPublication() })
                applyFilter(currentQuery)
            },
            onError = {
                allPins.clear()
                applyFilter(currentQuery)
            }
        )
    }

    private fun applyFilter(query: String) {
        val trimmed = query.trim()
        val tokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }

        pinList.clear()
        pinList.addAll(
            allPins.filter { pin -> matchesQuery(pin, trimmed, tokens) }
        )

        updateEmptyState()
        adapter.notifyDataSetChanged()
        binding.recyclerPins.scheduleLayoutAnimation()
    }

    private fun matchesQuery(pin: Pin, trimmedQuery: String, tokens: List<String>): Boolean {
        if (trimmedQuery.isEmpty()) return true

        val phrase = trimmedQuery.lowercase()
        val keywordSet = pin.keywords.map { it.lowercase() }.toSet()
        val text = buildString {
            append(pin.title.lowercase())
            append(" ")
            append(pin.description.lowercase())
            append(" ")
            append(pin.category.lowercase())
            append(" ")
            append(pin.userName.lowercase())
        }

        if (phrase.length >= 2 && (keywordSet.contains(phrase) || text.contains(phrase))) {
            return true
        }

        if (tokens.isEmpty()) return false

        // Require all tokens to be present in keywords or text.
        return tokens.all { token ->
            keywordSet.contains(token) || text.contains(token)
        }
    }

    private fun updateEmptyState() {
        binding.textEmpty.visibility = if (pinList.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onResume() {
        super.onResume()
        loadPins()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
