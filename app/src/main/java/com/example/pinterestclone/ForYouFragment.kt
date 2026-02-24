package com.example.pinterestclone

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.example.pinterestclone.adapters.PinAdapter
import com.example.pinterestclone.data.MobileApi
import com.example.pinterestclone.databinding.FragmentPinsBinding
import com.example.pinterestclone.models.Pin
import com.example.pinterestclone.models.isBlockedPublication

class ForYouFragment : Fragment() {

    private var _binding: FragmentPinsBinding? = null
    private val binding: FragmentPinsBinding
        get() = checkNotNull(_binding) { "Binding only valid between onCreateView and onDestroyView" }

    private val pinList = mutableListOf<Pin>()
    private lateinit var adapter: PinAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentPinsBinding.inflate(inflater, container, false)

        setupRecyclerView()
        loadPins()

        return binding.root
    }

    private fun setupRecyclerView() {
        adapter = PinAdapter(pinList)
        binding.recyclerPins.adapter = adapter
        val manager = StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL)
        manager.gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
        binding.recyclerPins.layoutManager = manager
        binding.recyclerPins.setPadding(12, 12, 12, 12)
        binding.recyclerPins.clipToPadding = false
        binding.recyclerPins.itemAnimator = null
    }

    private fun loadPins() {
        MobileApi.fetchPins(
            limit = 200,
            onSuccess = { pins ->
                val currentBinding = _binding ?: return@fetchPins
                val ranked = rankPins(
                    pins.filterNot { it.isBlockedPublication() }
                )
                pinList.clear()
                pinList.addAll(ranked)
                updateEmptyState(currentBinding)
                adapter.notifyDataSetChanged()
                currentBinding.recyclerPins.scheduleLayoutAnimation()
            },
            onError = {
                val currentBinding = _binding ?: return@fetchPins
                pinList.clear()
                updateEmptyState(currentBinding)
                adapter.notifyDataSetChanged()
            }
        )
    }

    private fun rankPins(pins: List<Pin>): List<Pin> {
        return pins.sortedByDescending { pin ->
            val popularity = (pin.likeCount * 2L) + (pin.saveCount * 3L)
            (pin.timestamp / 1_000L) + popularity
        }
    }

    private fun updateEmptyState(currentBinding: FragmentPinsBinding) {
        currentBinding.textEmpty.visibility = if (pinList.isEmpty()) View.VISIBLE else View.GONE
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
