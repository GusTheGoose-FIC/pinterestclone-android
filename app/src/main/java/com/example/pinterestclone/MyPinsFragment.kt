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
import com.google.firebase.auth.FirebaseAuth

class MyPinsFragment : Fragment() {

    private var _binding: FragmentPinsBinding? = null
    private val binding get() = _binding!!

    private val auth = FirebaseAuth.getInstance()

    private val pinList = mutableListOf<Pin>()
    private lateinit var adapter: PinAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentPinsBinding.inflate(inflater, container, false)

        adapter = PinAdapter(pinList)
        binding.recyclerPins.adapter = adapter
        val manager = StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL)
        manager.gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
        binding.recyclerPins.layoutManager = manager
        binding.recyclerPins.itemAnimator = null

        loadMyPins()

        return binding.root
    }

    private fun loadMyPins() {

        val email = auth.currentUser?.email.orEmpty()
        if (email.isBlank()) {
            pinList.clear()
            updateEmptyState()
            adapter.notifyDataSetChanged()
            return
        }

        MobileApi.fetchPins(
            userEmail = email,
            limit = 200,
            onSuccess = { pins ->
                pinList.clear()
                pinList.addAll(
                    pins.filterNot { it.isBlockedPublication() }
                )

                updateEmptyState()
                adapter.notifyDataSetChanged()
                binding.recyclerPins.scheduleLayoutAnimation()
            },
            onError = {
                pinList.clear()
                updateEmptyState()
                adapter.notifyDataSetChanged()
            }
        )
    }

    private fun updateEmptyState() {
        binding.textEmpty.visibility = if (pinList.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onResume() {
        super.onResume()
        loadMyPins()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
