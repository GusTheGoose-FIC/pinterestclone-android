package com.example.pinterestclone

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.core.widget.addTextChangedListener
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.example.pinterestclone.adapters.PinAdapter
import com.example.pinterestclone.data.MobileApi
import com.example.pinterestclone.data.MobileProfile
import com.example.pinterestclone.databinding.ActivityUserProfileBinding
import com.example.pinterestclone.databinding.DialogEditMobileProfileBinding
import com.example.pinterestclone.models.Pin
import com.example.pinterestclone.models.isBlockedPublication
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class UserProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityUserProfileBinding
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    private val pinList = mutableListOf<Pin>()
    private lateinit var adapter: PinAdapter

    private var currentProfile: MobileProfile? = null
    private var targetUserId: String = ""
    private var targetEmail: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUserProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        targetUserId = intent.getStringExtra("profileUserId").orEmpty().trim()
        targetEmail = intent.getStringExtra("profileEmail").orEmpty().trim()

        adapter = PinAdapter(pinList)
        binding.recyclerProfilePins.adapter = adapter
        val manager = StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL)
        manager.gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
        binding.recyclerProfilePins.layoutManager = manager
        binding.recyclerProfilePins.itemAnimator = null

        binding.btnBack.setOnClickListener { finish() }
        binding.btnEditProfile.setOnClickListener {
            val profile = currentProfile ?: return@setOnClickListener
            showEditDialog(profile)
        }

        loadProfile()
    }

    private fun loadProfile() {
        val viewerEmail = auth.currentUser?.email.orEmpty()
        val onSuccess: (MobileProfile) -> Unit = { profile ->
            currentProfile = profile
            targetUserId = profile.id
            targetEmail = profile.email
            applyProfile(profile)
            syncOwnerProfileCache(profile)
            loadPins(profile)
        }

        val onError: (String) -> Unit = {
            Toast.makeText(this, "No se pudo cargar el perfil", Toast.LENGTH_SHORT).show()
            finish()
        }

        when {
            targetUserId.isNotBlank() -> {
                MobileApi.fetchProfileById(
                    userId = targetUserId,
                    viewerEmail = viewerEmail,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
            targetEmail.isNotBlank() -> {
                MobileApi.fetchProfileByEmail(
                    email = targetEmail,
                    viewerEmail = viewerEmail,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
            viewerEmail.isNotBlank() -> {
                MobileApi.fetchProfileByEmail(
                    email = viewerEmail,
                    viewerEmail = viewerEmail,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
            else -> {
                onError("No hay usuario")
            }
        }
    }

    private fun applyProfile(profile: MobileProfile) {
        val username = profile.username.ifBlank { "Usuario" }
        val bio = profile.bio.ifBlank { "Sin bio por ahora" }
        val phone = profile.phone.trim()
        val viewerEmail = auth.currentUser?.email.orEmpty()
        val isOwner = viewerEmail.equals(profile.email, ignoreCase = true) || profile.canEdit
        val initialSource = if (username.isNotBlank()) username else profile.email
        val initial = initialSource.firstOrNull()?.uppercaseChar()?.toString() ?: "U"

        binding.textProfileName.text = username
        binding.textProfileEmail.text = profile.email
        binding.textProfilePhone.text = if (phone.isBlank()) "" else "Tel: $phone"
        binding.textProfilePhone.visibility = if (phone.isBlank()) View.GONE else View.VISIBLE
        binding.textProfileBio.text = bio
        binding.textProfilePins.text = profile.pinsCount.toString()
        binding.textProfileSaved.text = profile.savedCount.toString()
        binding.textProfileLikes.text = profile.likesCount.toString()
        binding.textProfileMeta.text = "${profile.followersCount} seguidores • ${profile.followingCount} seguidos"
        binding.textProfileMeta.visibility = View.VISIBLE
        binding.btnEditProfile.visibility = if (isOwner) View.VISIBLE else View.GONE
        binding.textProfileAvatarInitial.text = initial

        if (profile.coverUrl.isNotBlank()) {
            Glide.with(this)
                .load(profile.coverUrl)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .centerCrop()
                .into(binding.imageProfileCover)
        } else {
            Glide.with(this).clear(binding.imageProfileCover)
            binding.imageProfileCover.setImageDrawable(null)
        }

        if (profile.avatarUrl.isNotBlank()) {
            binding.textProfileAvatarInitial.visibility = View.GONE
            Glide.with(this)
                .load(profile.avatarUrl)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .centerCrop()
                .into(binding.imageProfileAvatar)
        } else {
            Glide.with(this).clear(binding.imageProfileAvatar)
            binding.imageProfileAvatar.setImageDrawable(null)
            binding.textProfileAvatarInitial.visibility = View.VISIBLE
        }
    }

    private fun loadPins(profile: MobileProfile) {
        MobileApi.fetchPins(
            userId = profile.id,
            userEmail = if (profile.id.isBlank()) profile.email else "",
            limit = 200,
            onSuccess = { pins ->
                pinList.clear()
                pinList.addAll(pins.filterNot { it.isBlockedPublication() })
                adapter.notifyDataSetChanged()
                binding.textProfileEmpty.visibility = if (pinList.isEmpty()) View.VISIBLE else View.GONE
            },
            onError = {
                pinList.clear()
                adapter.notifyDataSetChanged()
                binding.textProfileEmpty.visibility = View.VISIBLE
            }
        )
    }

    private fun showEditDialog(profile: MobileProfile) {
        val actorEmail = auth.currentUser?.email.orEmpty()
        if (actorEmail.isBlank() || !actorEmail.equals(profile.email, ignoreCase = true)) {
            Toast.makeText(this, "Solo puedes editar tu perfil", Toast.LENGTH_SHORT).show()
            return
        }

        val dialogBinding = DialogEditMobileProfileBinding.inflate(LayoutInflater.from(this))
        dialogBinding.etProfileUsername.setText(profile.username)
        dialogBinding.etProfilePhone.setText(profile.phone)
        dialogBinding.etProfileAvatarUrl.setText(profile.avatarUrl)
        dialogBinding.etProfileCoverUrl.setText(profile.coverUrl)
        dialogBinding.etProfileBio.setText(profile.bio)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Editar perfil")
            .setView(dialogBinding.root)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .show()

        val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)

        fun usernameError(username: String): String? {
            if (username.length < 4) return "Mínimo 4 caracteres"
            if (username.length > 24) return "Máximo 24 caracteres"
            if (username.all { it.isDigit() }) return "No puede ser solo números"
            if (username.equals(profile.email, ignoreCase = true)) return "No puede ser igual al correo"
            return null
        }

        fun updateSaveState() {
            val username = dialogBinding.etProfileUsername.text?.toString().orEmpty().trim()
            val error = usernameError(username)
            dialogBinding.etProfileUsername.error = error
            saveButton.isEnabled = error == null
        }

        dialogBinding.etProfileUsername.addTextChangedListener { updateSaveState() }
        updateSaveState()

        saveButton.setOnClickListener {
            val username = dialogBinding.etProfileUsername.text?.toString().orEmpty().trim()
            val phone = dialogBinding.etProfilePhone.text?.toString().orEmpty().trim()
            val avatarUrl = dialogBinding.etProfileAvatarUrl.text?.toString().orEmpty().trim()
            val coverUrl = dialogBinding.etProfileCoverUrl.text?.toString().orEmpty().trim()
            val bio = dialogBinding.etProfileBio.text?.toString().orEmpty().trim()
            val error = usernameError(username)
            if (error != null) {
                dialogBinding.etProfileUsername.error = error
                return@setOnClickListener
            }

            saveButton.isEnabled = false
            MobileApi.updateProfileByEmail(
                email = profile.email,
                username = username,
                bio = bio,
                phone = phone,
                avatarUrl = avatarUrl,
                coverUrl = coverUrl,
                actorEmail = actorEmail,
                onSuccess = { updated ->
                    currentProfile = updated
                    applyProfile(updated)
                    syncOwnerProfileCache(updated)
                    dialog.dismiss()
                },
                onError = {
                    saveButton.isEnabled = true
                    Toast.makeText(this, "No se pudo guardar el perfil", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    private fun syncOwnerProfileCache(profile: MobileProfile) {
        val user = auth.currentUser ?: return
        val currentEmail = user.email.orEmpty()
        if (!currentEmail.equals(profile.email, ignoreCase = true)) return

        val payload = mapOf(
            "name" to profile.username,
            "username" to profile.username,
            "bio" to profile.bio,
            "phone" to profile.phone,
            "photoUrl" to profile.avatarUrl,
            "avatarUrl" to profile.avatarUrl,
            "profileImageUrl" to profile.avatarUrl,
            "coverUrl" to profile.coverUrl,
            "backgroundUrl" to profile.coverUrl,
            "bannerUrl" to profile.coverUrl,
            "headerUrl" to profile.coverUrl
        )

        firestore.collection("users")
            .document(user.uid)
            .set(payload, SetOptions.merge())
    }
}
