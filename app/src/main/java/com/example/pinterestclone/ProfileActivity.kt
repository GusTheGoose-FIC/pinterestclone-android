package com.example.pinterestclone

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.example.pinterestclone.adapters.PinAdapter
import com.example.pinterestclone.databinding.ActivityProfileBinding
import com.example.pinterestclone.models.Pin
import com.example.pinterestclone.models.isBlockedPublication
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    private val userPinList = mutableListOf<Pin>()
    private lateinit var adapter: PinAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.textEmail.text = auth.currentUser?.email

        adapter = PinAdapter(userPinList)
        binding.recyclerUserPins.adapter = adapter
        val manager = StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL)
        manager.gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
        binding.recyclerUserPins.layoutManager = manager
        binding.recyclerUserPins.itemAnimator = null

        loadSavedPins()

        binding.btnLogout.setOnClickListener {
            auth.signOut()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private fun loadSavedPins() {

        val userId = auth.currentUser?.uid ?: return

        firestore.collection("saved_pins")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { savedDocs ->

                userPinList.clear()

                for (doc in savedDocs) {

                    val pinId = doc.getString("pinId")

                    if (pinId != null) {
                        firestore.collection("pins")
                            .document(pinId)
                            .get()
                            .addOnSuccessListener { pinDoc ->

                                val pin = pinDoc.toObject(Pin::class.java)
                                if (pin != null && !pin.isBlockedPublication()) {
                                    userPinList.add(pin)
                                    adapter.notifyDataSetChanged()
                                }
                            }
                    }
                }
            }
    }
}
