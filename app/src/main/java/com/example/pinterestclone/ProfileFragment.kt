package com.example.pinterestclone

import android.content.Intent
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.example.pinterestclone.data.MobileApi
import com.example.pinterestclone.data.MobileProfile
import com.example.pinterestclone.databinding.DialogEditProfileBinding
import com.example.pinterestclone.databinding.FragmentProfileBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()

    private var userListener: ListenerRegistration? = null
    private var pinsCountListener: ListenerRegistration? = null
    private var savedCountListener: ListenerRegistration? = null
    private var likesCountListener: ListenerRegistration? = null
    private val usernameCheckHandler = Handler(Looper.getMainLooper())
    private var usernameCheckRunnable: Runnable? = null
    private var usernameAvailable: Boolean? = null
    private var backendProfileSnapshot: MobileProfile? = null
    private val cloudinaryClient = OkHttpClient()
    private val cloudinaryName = "dfpequnlb"
    private val cloudinaryUploadPreset = "pinterest_clone"
    private val localProfilePrefsName = "local_profile_images"
    private var profileSyncInFlight = false
    private var lastProfileSyncSignature: String? = null
    private var lastBackendMediaSignature: String? = null

    private val pickAvatarLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                uploadProfileImage(uri, "avatar")
            }
        }

    private val pickCoverLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                uploadProfileImage(uri, "cover")
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentProfileBinding.inflate(inflater, container, false)

        binding.textEmail.text = auth.currentUser?.email ?: "Usuario"

        val adapter = ProfilePagerAdapter(requireActivity())
        binding.viewPager.adapter = adapter

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->

            when (position) {
                0 -> tab.setIcon(R.drawable.ic_pin)
                1 -> tab.setIcon(R.drawable.ic_heart)
            }

        }.attach()

        loadProfile()
        attachCounts()

        binding.btnEditProfile.setOnClickListener {
            showEditDialog()
        }

        binding.imageAvatar.setOnClickListener {
            pickAvatarLauncher.launch("image/*")
        }

        binding.imageCover.setOnClickListener {
            pickCoverLauncher.launch("image/*")
        }
        binding.iconEditAvatar.setOnClickListener {
            pickAvatarLauncher.launch("image/*")
        }
        binding.iconEditCover.setOnClickListener {
            pickCoverLauncher.launch("image/*")
        }

        binding.btnLogout.setOnClickListener {
            auth.signOut()
            startActivity(Intent(requireContext(), LoginActivity::class.java))
            requireActivity().finish()
        }

        return binding.root
    }

    private fun loadProfile() {
        val uid = auth.currentUser?.uid ?: return
        val email = auth.currentUser?.email.orEmpty()
        val defaultName = if (email.contains("@")) email.substringBefore("@") else "Usuario"

        userListener?.remove()
        userListener = firestore.collection("users")
            .document(uid)
            .addSnapshotListener { snapshot, _ ->
                val name = snapshot?.getString("name")?.ifBlank { defaultName }
                    ?: snapshot?.getString("username")?.ifBlank { defaultName }
                    ?: defaultName
                val bio = snapshot?.getString("bio")?.ifBlank { "Agrega una bio" } ?: "Agrega una bio"
                val age = snapshot?.getLong("age")?.toInt() ?: 0
                val location = snapshot?.getString("location")?.trim().orEmpty()
                val createdAt = snapshot?.getLong("createdAt") ?: 0L
                val avatarUrl = snapshot?.getString("photoUrl").orEmpty()
                    .ifBlank { snapshot?.getString("avatarUrl").orEmpty() }
                    .ifBlank { snapshot?.getString("profileImageUrl").orEmpty() }
                val coverUrl = snapshot?.getString("coverUrl").orEmpty()
                    .ifBlank { snapshot?.getString("backgroundUrl").orEmpty() }
                    .ifBlank { snapshot?.getString("bannerUrl").orEmpty() }
                    .ifBlank { snapshot?.getString("headerUrl").orEmpty() }
                val localAvatarUrl = getLocalProfileImageUri(uid, "avatar").orEmpty()
                val localCoverUrl = getLocalProfileImageUri(uid, "cover").orEmpty()

                val metaParts = ArrayList<String>(2)
                if (age in 13..120) {
                    metaParts.add("$age años")
                }
                if (location.isNotBlank()) {
                    metaParts.add(location)
                }
                val metaText = metaParts.joinToString(" • ")

                binding.textName.text = name
                binding.textBio.text = bio
                binding.textMeta.text = metaText
                binding.textMeta.visibility = if (metaText.isBlank()) View.GONE else View.VISIBLE
                val joined = formatJoinDate(createdAt)
                binding.textJoined.text = joined
                binding.textJoined.visibility = if (joined.isBlank()) View.GONE else View.VISIBLE

                val avatarToShow = if (avatarUrl.isNotBlank()) avatarUrl else localAvatarUrl
                val coverToShow = if (coverUrl.isNotBlank()) coverUrl else localCoverUrl

                if (avatarToShow.isNotBlank()) {
                    Glide.with(this)
                        .load(avatarToShow)
                        .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                        .circleCrop()
                        .into(binding.imageAvatar)
                } else {
                    Glide.with(this).clear(binding.imageAvatar)
                }
                if (coverToShow.isNotBlank()) {
                    Glide.with(this)
                        .load(coverToShow)
                        .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                        .centerCrop()
                        .into(binding.imageCover)
                } else {
                    Glide.with(this).clear(binding.imageCover)
                }

                if (email.isNotBlank()) {
                    syncFirebaseProfileToBackendIfNeeded(
                        email = email,
                        localName = name,
                        localBio = bio,
                        localAvatarUrl = avatarUrl,
                        localCoverUrl = coverUrl
                    )
                }
            }

        if (email.isNotBlank()) {
            MobileApi.fetchProfileByEmail(
                email = email,
                viewerEmail = email,
                onSuccess = { profile ->
                    applyBackendProfileToUi(profile, defaultName)
                },
                onError = { /* Fallback silencioso a Firestore */ }
            )
        }
    }

    private fun attachCounts() {
        val email = auth.currentUser?.email.orEmpty()
        if (email.isBlank()) return

        pinsCountListener?.remove()
        savedCountListener?.remove()
        likesCountListener?.remove()

        if (email.isNotBlank()) {
            MobileApi.fetchProfileByEmail(
                email = email,
                viewerEmail = email,
                onSuccess = { profile ->
                    binding.textCountPins.text = profile.pinsCount.toString()
                    binding.textCountLikes.text = profile.likesCount.toString()
                    binding.textCountSaved.text = profile.savedCount.toString()
                },
                onError = { /* Fallback silencioso */ }
            )
        }
    }

    private fun applyBackendProfileToUi(profile: MobileProfile, defaultName: String) {
        backendProfileSnapshot = profile
        val backendName = normalizeSpaces(profile.username)
        val backendHasCustomName =
            backendName.isNotBlank() && !backendName.equals(profile.email, ignoreCase = true)
        val currentName = normalizeSpaces(binding.textName.text?.toString().orEmpty())
        val currentBio = binding.textBio.text?.toString().orEmpty().trim()

        if (backendHasCustomName) {
            binding.textName.text = backendName
        } else if (currentName.isBlank()) {
            binding.textName.text = defaultName
        }

        if (profile.bio.isNotBlank()) {
            binding.textBio.text = profile.bio
        } else if (currentBio.isBlank()) {
            binding.textBio.text = "Agrega una bio"
        }

        binding.textCountPins.text = profile.pinsCount.toString()
        binding.textCountLikes.text = profile.likesCount.toString()
        binding.textCountSaved.text = profile.savedCount.toString()

        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isNotBlank()) {
            syncBackendMediaCache(uid, profile)
        }

        if (profile.avatarUrl.isNotBlank()) {
            Glide.with(this)
                .load(profile.avatarUrl)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .circleCrop()
                .into(binding.imageAvatar)
        } else {
            Glide.with(this).clear(binding.imageAvatar)
        }
        if (profile.coverUrl.isNotBlank()) {
            Glide.with(this)
                .load(profile.coverUrl)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .centerCrop()
                .into(binding.imageCover)
        } else {
            Glide.with(this).clear(binding.imageCover)
        }
    }

    private fun syncBackendMediaCache(uid: String, profile: MobileProfile) {
        val backendAvatar = profile.avatarUrl.trim()
        val backendCover = profile.coverUrl.trim()
        val signature = "${uid.lowercase(Locale.getDefault())}|$backendAvatar|$backendCover"
        if (lastBackendMediaSignature == signature) return
        lastBackendMediaSignature = signature

        val localAvatar = getLocalProfileImageUri(uid, "avatar").orEmpty()
        val localCover = getLocalProfileImageUri(uid, "cover").orEmpty()
        if (localAvatar.isNotBlank() && !localAvatar.equals(backendAvatar, ignoreCase = true)) {
            clearLocalProfileImageUri(uid, "avatar")
        }
        if (localCover.isNotBlank() && !localCover.equals(backendCover, ignoreCase = true)) {
            clearLocalProfileImageUri(uid, "cover")
        }

        val payload = mapOf(
            "photoUrl" to backendAvatar,
            "avatarUrl" to backendAvatar,
            "profileImageUrl" to backendAvatar,
            "coverUrl" to backendCover,
            "backgroundUrl" to backendCover,
            "bannerUrl" to backendCover,
            "headerUrl" to backendCover
        )
        firestore.collection("users")
            .document(uid)
            .set(payload, SetOptions.merge())
    }

    private fun syncFirebaseProfileToBackendIfNeeded(
        email: String,
        localName: String,
        localBio: String,
        localAvatarUrl: String,
        localCoverUrl: String,
        allowMediaOverwrite: Boolean = false
    ) {
        val normalizedEmail = email.trim()
        if (normalizedEmail.isBlank()) return

        val preferredUsername = normalizeSpaces(localName)
        val preferredBio = localBio.trim().let {
            if (it.equals("Agrega una bio", ignoreCase = true)) "" else it
        }
        val preferredAvatar = localAvatarUrl.trim().takeIf {
            it.startsWith("http://", true) || it.startsWith("https://", true)
        }.orEmpty()
        val preferredCover = localCoverUrl.trim().takeIf {
            it.startsWith("http://", true) || it.startsWith("https://", true)
        }.orEmpty()

        val signature = "${normalizedEmail.lowercase(Locale.getDefault())}|$preferredUsername|$preferredBio|$preferredAvatar|$preferredCover"
        if (profileSyncInFlight || lastProfileSyncSignature == signature) return

        profileSyncInFlight = true
        MobileApi.fetchProfileByEmail(
            email = normalizedEmail,
            viewerEmail = normalizedEmail,
            onSuccess = { backend ->
                val backendUsername = normalizeSpaces(backend.username)
                val backendBio = backend.bio.trim()
                val backendAvatar = backend.avatarUrl.trim()
                val backendCover = backend.coverUrl.trim()
                val backendNameIsDefault =
                    backendUsername.isBlank() || backendUsername.equals(backend.email, ignoreCase = true)

                val shouldSyncUsername =
                    preferredUsername.isNotBlank() &&
                        !preferredUsername.equals(normalizedEmail, ignoreCase = true) &&
                        backendNameIsDefault &&
                        !backendUsername.equals(preferredUsername, ignoreCase = true)

                val shouldSyncBio =
                    preferredBio.isNotBlank() && backendBio.isBlank()
                val shouldSyncAvatar =
                    preferredAvatar.isNotBlank() &&
                        (backendAvatar.isBlank() ||
                            (allowMediaOverwrite &&
                                !backendAvatar.equals(preferredAvatar, ignoreCase = true)))
                val shouldSyncCover =
                    preferredCover.isNotBlank() &&
                        (backendCover.isBlank() ||
                            (allowMediaOverwrite &&
                                !backendCover.equals(preferredCover, ignoreCase = true)))

                if (!shouldSyncUsername && !shouldSyncBio && !shouldSyncAvatar && !shouldSyncCover) {
                    profileSyncInFlight = false
                    lastProfileSyncSignature = signature
                    return@fetchProfileByEmail
                }

                MobileApi.updateProfileByEmail(
                    email = normalizedEmail,
                    username = if (shouldSyncUsername) preferredUsername else backendUsername,
                    bio = if (shouldSyncBio) preferredBio else backendBio,
                    phone = backend.phone,
                    avatarUrl = if (shouldSyncAvatar) preferredAvatar else null,
                    coverUrl = if (shouldSyncCover) preferredCover else null,
                    actorEmail = normalizedEmail,
                    onSuccess = { updated ->
                        profileSyncInFlight = false
                        lastProfileSyncSignature = signature
                        backendProfileSnapshot = updated
                    },
                    onError = {
                        profileSyncInFlight = false
                    }
                )
            },
            onError = {
                profileSyncInFlight = false
            }
        )
    }

    private fun showEditDialog() {
        val uid = auth.currentUser?.uid ?: return

        val dialogBinding = DialogEditProfileBinding.inflate(layoutInflater)
        dialogBinding.etUsername.setText(binding.textName.text.toString())
        dialogBinding.etName.setText(binding.textName.text.toString())
        dialogBinding.etBio.setText(binding.textBio.text.toString())

        firestore.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { snapshot ->
                val username = snapshot.getString("username").orEmpty()
                val age = snapshot.getLong("age")?.toInt() ?: 0
                val location = snapshot.getString("location").orEmpty()
                if (username.isNotBlank()) dialogBinding.etUsername.setText(username)
                if (age > 0) dialogBinding.etAge.setText(age.toString())
                dialogBinding.etLocation.setText(location)
            }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Editar perfil")
            .setView(dialogBinding.root)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .show()

        val saveButton = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
        saveButton.isEnabled = false

        fun updateSaveEnabled() {
            saveButton.isEnabled = isDialogValid(dialogBinding)
        }

        dialogBinding.etUsername.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateDialogUsername(dialogBinding)
        }
        dialogBinding.etAge.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateDialogAge(dialogBinding)
        }
        dialogBinding.etLocation.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateDialogLocation(dialogBinding)
        }
        dialogBinding.etUsername.addTextChangedListener {
            dialogBinding.etUsername.error = null
            usernameAvailable = null
            updateDialogHelperTexts(dialogBinding)
            updateSaveEnabled()
        }
        dialogBinding.etAge.addTextChangedListener {
            dialogBinding.etAge.error = null
            updateDialogHelperTexts(dialogBinding)
            updateSaveEnabled()
        }
        dialogBinding.etLocation.addTextChangedListener {
            dialogBinding.etLocation.error = null
            updateDialogHelperTexts(dialogBinding)
            updateSaveEnabled()
        }
        dialogBinding.etName.addTextChangedListener { updateSaveEnabled() }
        dialogBinding.etBio.addTextChangedListener { updateSaveEnabled() }

        updateSaveEnabled()
        updateDialogHelperTexts(dialogBinding)

        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (!validateDialogUsername(dialogBinding)) return@setOnClickListener
            if (!validateDialogAge(dialogBinding)) return@setOnClickListener
            if (!validateDialogLocation(dialogBinding)) return@setOnClickListener

            val usernameInput = normalizeSpaces(dialogBinding.etUsername.text?.toString().orEmpty())
            val bio = dialogBinding.etBio.text?.toString()?.trim().orEmpty()
            val email = auth.currentUser?.email.orEmpty()
            if (email.isBlank()) return@setOnClickListener

            MobileApi.updateProfileByEmail(
                email = email,
                username = usernameInput,
                bio = bio,
                phone = backendProfileSnapshot?.phone.orEmpty(),
                onSuccess = { profile ->
                    backendProfileSnapshot = profile
                    binding.textName.text = if (profile.username.isBlank()) usernameInput else profile.username
                    binding.textBio.text = if (profile.bio.isBlank()) "Agrega una bio" else profile.bio
                    binding.textCountPins.text = profile.pinsCount.toString()
                    binding.textCountLikes.text = profile.likesCount.toString()
                    binding.textCountSaved.text = profile.savedCount.toString()
                    dialog.dismiss()
                },
                onError = {
                    Toast.makeText(requireContext(), "No se pudo guardar en backend", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    @Suppress("UNUSED_PARAMETER")
    private fun checkUsernameAvailable(usernameLower: String, currentUid: String, onResult: (Boolean) -> Unit) {
        onResult(true)
    }

    private fun normalizeSpaces(value: String): String {
        return value.trim().replace(Regex("\\s+"), " ")
    }

    private fun formatJoinDate(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val sdf = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        return "Miembro desde ${sdf.format(Date(timestamp))}"
    }

    private fun uploadProfileImage(uri: android.net.Uri, type: String) {
        val uid = auth.currentUser?.uid ?: return
        val bytes = compressProfileImage(uri, type) ?: run {
            Toast.makeText(requireContext(), "No se pudo leer la imagen", Toast.LENGTH_SHORT).show()
            return
        }

        val localUri = saveProfileImageLocally(uid, type, bytes)
        if (localUri != null) {
            setLocalProfileImageUri(uid, type, localUri)
            if (type == "avatar") {
                Glide.with(this)
                    .load(localUri)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .circleCrop()
                    .into(binding.imageAvatar)
            } else {
                Glide.with(this)
                    .load(localUri)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .centerCrop()
                    .into(binding.imageCover)
            }
            Toast.makeText(requireContext(), "Imagen actualizada localmente. Sincronizando...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(requireContext(), "No se pudo guardar localmente. Se intentará sincronizar igual.", Toast.LENGTH_SHORT).show()
        }

        uploadProfileImageToCloudinary(bytes, uid, type)
    }

    private fun buildProfileStorageRefs(uid: String, fileName: String): List<StorageReference> {
        val candidates = LinkedHashSet<String>()
        val appOptions = FirebaseApp.getInstance().options
        val configuredBucket = appOptions.storageBucket?.trim().orEmpty().removePrefix("gs://")
        val projectId = appOptions.projectId?.trim().orEmpty()

        if (configuredBucket.isNotBlank()) {
            candidates.add(configuredBucket)
        }
        if (projectId.isNotBlank()) {
            candidates.add("$projectId.appspot.com")
            candidates.add("$projectId.firebasestorage.app")
        }

        val refs = mutableListOf<StorageReference>()
        for (bucket in candidates) {
            val bucketUri = "gs://$bucket"
            try {
                refs.add(
                    FirebaseStorage.getInstance(bucketUri)
                        .reference
                        .child("users/$uid/$fileName")
                )
            } catch (_: IllegalArgumentException) {
                // Skip malformed bucket values and continue with the next candidate.
            }
        }

        if (refs.isEmpty()) {
            refs.add(storage.reference.child("users/$uid/$fileName"))
        }
        return refs
    }

    private fun uploadProfileImageWithBucketFallback(
        refs: List<StorageReference>,
        index: Int,
        bytes: ByteArray,
        uid: String,
        type: String
    ) {
        if (index >= refs.size) {
            uploadProfileImageToCloudinary(bytes, uid, type)
            return
        }

        val storageRef = refs[index]
        storageRef.putBytes(bytes)
            .addOnSuccessListener {
                storageRef.downloadUrl
                    .addOnSuccessListener { url ->
                        saveProfileImageUrl(uid, type, url.toString())
                    }
                    .addOnFailureListener {
                        Toast.makeText(requireContext(), "La imagen se subió, pero no se pudo obtener la URL", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener { error ->
                val code = (error as? StorageException)?.errorCode
                val shouldRetryNextBucket =
                    (code == StorageException.ERROR_OBJECT_NOT_FOUND ||
                        code == StorageException.ERROR_BUCKET_NOT_FOUND ||
                        code == StorageException.ERROR_PROJECT_NOT_FOUND) &&
                        index < refs.lastIndex

                if (shouldRetryNextBucket) {
                    uploadProfileImageWithBucketFallback(refs, index + 1, bytes, uid, type)
                    return@addOnFailureListener
                }

                val storageNotFound =
                    code == StorageException.ERROR_OBJECT_NOT_FOUND ||
                        code == StorageException.ERROR_BUCKET_NOT_FOUND ||
                        code == StorageException.ERROR_PROJECT_NOT_FOUND

                if (storageNotFound) {
                    uploadProfileImageToCloudinary(bytes, uid, type)
                    return@addOnFailureListener
                }

                val message = when (code) {
                    StorageException.ERROR_NOT_AUTHENTICATED -> "Inicia sesión de nuevo para subir la imagen"
                    StorageException.ERROR_NOT_AUTHORIZED -> "No tienes permiso para subir en Storage"
                    StorageException.ERROR_QUOTA_EXCEEDED -> "Se alcanzó la cuota de Firebase Storage"
                    StorageException.ERROR_RETRY_LIMIT_EXCEEDED -> "Tiempo de espera agotado al subir imagen"
                    else -> "Error al subir imagen"
                }
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
            }
    }

    private fun saveProfileImageUrl(uid: String, type: String, imageUrl: String) {
        val payload = if (type == "avatar") {
            mapOf(
                "photoUrl" to imageUrl,
                "avatarUrl" to imageUrl,
                "profileImageUrl" to imageUrl
            )
        } else {
            mapOf(
                "coverUrl" to imageUrl,
                "backgroundUrl" to imageUrl,
                "bannerUrl" to imageUrl,
                "headerUrl" to imageUrl
            )
        }
        firestore.collection("users")
            .document(uid)
            .set(payload, SetOptions.merge())
            .addOnSuccessListener {
                clearLocalProfileImageUri(uid, type)
                Toast.makeText(requireContext(), "Actualizado", Toast.LENGTH_SHORT).show()
                val email = auth.currentUser?.email.orEmpty()
                if (email.isNotBlank()) {
                    syncFirebaseProfileToBackendIfNeeded(
                        email = email,
                        localName = binding.textName.text?.toString().orEmpty(),
                        localBio = binding.textBio.text?.toString().orEmpty(),
                        localAvatarUrl = if (type == "avatar") imageUrl else "",
                        localCoverUrl = if (type == "cover") imageUrl else "",
                        allowMediaOverwrite = true
                    )
                }
            }
            .addOnFailureListener {
                Toast.makeText(requireContext(), "Imagen subida, pero no se pudo guardar el perfil", Toast.LENGTH_SHORT).show()
            }
    }

    private fun localProfilePrefs() =
        requireContext().getSharedPreferences(localProfilePrefsName, Context.MODE_PRIVATE)

    private fun localProfileImageKey(uid: String, type: String): String = "${uid}_$type"

    private fun setLocalProfileImageUri(uid: String, type: String, uri: String) {
        localProfilePrefs()
            .edit()
            .putString(localProfileImageKey(uid, type), uri)
            .apply()
    }

    private fun clearLocalProfileImageUri(uid: String, type: String) {
        localProfilePrefs()
            .edit()
            .remove(localProfileImageKey(uid, type))
            .apply()
    }

    private fun getLocalProfileImageUri(uid: String, type: String): String? {
        return localProfilePrefs().getString(localProfileImageKey(uid, type), null)
    }

    private fun saveProfileImageLocally(uid: String, type: String, bytes: ByteArray): String? {
        return try {
            val dir = File(requireContext().filesDir, "profile_images/$uid")
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val fileName = if (type == "avatar") "avatar_local.jpg" else "cover_local.jpg"
            val file = File(dir, fileName)
            FileOutputStream(file).use { output ->
                output.write(bytes)
            }
            file.toURI().toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun uploadProfileImageToCloudinary(bytes: ByteArray, uid: String, type: String) {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "$type.jpg",
                bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
            )
            .addFormDataPart("upload_preset", cloudinaryUploadPreset)
            .addFormDataPart("folder", "users/$uid")
            .build()

        val request = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$cloudinaryName/image/upload")
            .post(requestBody)
            .build()

        cloudinaryClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                activity?.runOnUiThread {
                    uploadProfileImageToBackend(bytes, uid, type)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    activity?.runOnUiThread {
                        uploadProfileImageToBackend(bytes, uid, type)
                    }
                    response.close()
                    return
                }

                val body = response.body?.string()
                response.close()
                val secureUrl = try {
                    JSONObject(body.orEmpty()).getString("secure_url")
                } catch (_: Exception) {
                    null
                }

                if (secureUrl.isNullOrBlank()) {
                    activity?.runOnUiThread {
                        uploadProfileImageToBackend(bytes, uid, type)
                    }
                    return
                }

                activity?.runOnUiThread {
                    saveProfileImageUrl(uid, type, secureUrl)
                }
            }
        })
    }

    private fun uploadProfileImageToBackend(bytes: ByteArray, uid: String, type: String) {
        val email = auth.currentUser?.email.orEmpty()
        if (email.isBlank()) {
            context?.let {
                Toast.makeText(it, "No se pudo sincronizar imagen", Toast.LENGTH_SHORT).show()
            }
            return
        }

        MobileApi.uploadPinImage(
            userEmail = email,
            imageBytes = bytes,
            fileName = "profile-$type-${System.currentTimeMillis()}.jpg",
            onSuccess = { imageUrl ->
                saveProfileImageUrl(uid, type, imageUrl)
            },
            onError = {
                context?.let {
                    Toast.makeText(it, "No se pudo sincronizar imagen", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun compressProfileImage(uri: android.net.Uri, type: String): ByteArray? {
        val resolver = requireContext().contentResolver
        val boundsOptions = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { input ->
            android.graphics.BitmapFactory.decodeStream(input, null, boundsOptions)
        }

        val maxDim = if (type == "avatar") 800 else 1400
        var sampleSize = 1
        val (w, h) = boundsOptions.outWidth to boundsOptions.outHeight
        if (w > 0 && h > 0) {
            var halfW = w / 2
            var halfH = h / 2
            while ((halfW / sampleSize) >= maxDim || (halfH / sampleSize) >= maxDim) {
                sampleSize *= 2
            }
        }

        val decodeOptions = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }

        val bitmap = resolver.openInputStream(uri)?.use { input ->
            android.graphics.BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: return null

        val maxBytes = if (type == "avatar") 200 * 1024 else 500 * 1024
        var quality = 90
        var bytes: ByteArray
        do {
            val output = ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)
            bytes = output.toByteArray()
            quality -= 8
        } while (bytes.size > maxBytes && quality >= 60)

        bitmap.recycle()
        return bytes
    }

    private fun validateDialogUsername(dialogBinding: DialogEditProfileBinding): Boolean {
        dialogBinding.etUsername.error = null
        val usernameInput = normalizeSpaces(dialogBinding.etUsername.text?.toString().orEmpty())
        if (usernameInput.isBlank() || usernameInput.length < 4) {
            dialogBinding.etUsername.error = "Mínimo 4 caracteres"
            return false
        }
        if (usernameInput.length > 24) {
            dialogBinding.etUsername.error = "Máximo 24 caracteres"
            return false
        }
        if (usernameInput.all { it.isDigit() }) {
            dialogBinding.etUsername.error = "No puede ser solo números"
            return false
        }
        val email = auth.currentUser?.email.orEmpty()
        if (email.isNotBlank() && usernameInput.equals(email, ignoreCase = true)) {
            dialogBinding.etUsername.error = "No puede ser igual al correo"
            return false
        }
        return true
    }

    private fun validateDialogAge(dialogBinding: DialogEditProfileBinding): Boolean {
        dialogBinding.etAge.error = null
        val ageText = dialogBinding.etAge.text?.toString()?.trim().orEmpty()
        if (ageText.isNotEmpty()) {
            val age = ageText.toIntOrNull()
            if (age == null || age < 13 || age > 120) {
                dialogBinding.etAge.error = "Edad válida (13 - 120)"
                return false
            }
        }
        return true
    }

    private fun validateDialogLocation(dialogBinding: DialogEditProfileBinding): Boolean {
        dialogBinding.etLocation.error = null
        val location = dialogBinding.etLocation.text?.toString()?.trim().orEmpty()
        if (location.isNotBlank() && location.length < 2) {
            dialogBinding.etLocation.error = "Ubicación muy corta"
            return false
        }
        return true
    }

    private fun isDialogValid(dialogBinding: DialogEditProfileBinding): Boolean {
        val usernameInput = normalizeSpaces(dialogBinding.etUsername.text?.toString().orEmpty())
        if (usernameInput.isBlank() || usernameInput.length < 4 || usernameInput.length > 24) {
            return false
        }
        if (usernameInput.all { it.isDigit() }) return false
        val email = auth.currentUser?.email.orEmpty()
        if (email.isNotBlank() && usernameInput.equals(email, ignoreCase = true)) return false
        if (usernameAvailable == false) return false

        val ageText = dialogBinding.etAge.text?.toString()?.trim().orEmpty()
        if (ageText.isNotEmpty()) {
            val age = ageText.toIntOrNull() ?: return false
            if (age < 13 || age > 120) return false
        }

        val location = dialogBinding.etLocation.text?.toString()?.trim().orEmpty()
        if (location.isNotBlank() && location.length < 2) return false

        return true
    }

    private fun updateDialogHelperTexts(dialogBinding: DialogEditProfileBinding) {
        val usernameInput = normalizeSpaces(dialogBinding.etUsername.text?.toString().orEmpty())
        val email = auth.currentUser?.email.orEmpty()
        dialogBinding.etUsername.error = null
        dialogBinding.etAge.error = null
        dialogBinding.etLocation.error = null

        dialogBinding.etUsername.parent?.let { parent ->
            if (parent is com.google.android.material.textfield.TextInputLayout) {
                parent.helperText = when {
                    usernameInput.isBlank() -> "4 - 24 caracteres"
                    usernameInput.length < 4 -> "Mínimo 4 caracteres"
                    usernameInput.length > 24 -> "Máximo 24 caracteres"
                    usernameInput.all { it.isDigit() } -> "No puede ser solo números"
                    email.isNotBlank() && usernameInput.equals(email, ignoreCase = true) -> "No puede ser igual al correo"
                    else -> "Verificando..."
                }
            }
        }

        if (usernameInput.isNotBlank() &&
            usernameInput.length in 4..24 &&
            !usernameInput.all { it.isDigit() } &&
            !(email.isNotBlank() && usernameInput.equals(email, ignoreCase = true))
        ) {
            scheduleUsernameCheck(dialogBinding, usernameInput.lowercase(Locale.getDefault()))
        } else {
            dialogBinding.usernameProgress.visibility = View.GONE
        }

        val ageText = dialogBinding.etAge.text?.toString()?.trim().orEmpty()
        val age = ageText.toIntOrNull()
        dialogBinding.etAge.parent?.let { parent ->
            if (parent is com.google.android.material.textfield.TextInputLayout) {
                parent.helperText = when {
                    ageText.isBlank() -> "Opcional (13 - 120)"
                    age == null || age < 13 || age > 120 -> "Edad válida (13 - 120)"
                    else -> null
                }
            }
        }

        val location = dialogBinding.etLocation.text?.toString()?.trim().orEmpty()
        dialogBinding.etLocation.parent?.let { parent ->
            if (parent is com.google.android.material.textfield.TextInputLayout) {
                parent.helperText = when {
                    location.isBlank() -> "Opcional"
                    location.length < 2 -> "Mínimo 2 caracteres"
                    else -> null
                }
            }
        }
    }

    private fun scheduleUsernameCheck(
        dialogBinding: DialogEditProfileBinding,
        usernameLower: String
    ) {
        usernameCheckRunnable?.let { usernameCheckHandler.removeCallbacks(it) }

        val currentUid = auth.currentUser?.uid ?: return

        dialogBinding.usernameProgress.visibility = View.VISIBLE

        val runnable = Runnable {
            checkUsernameAvailable(usernameLower, currentUid) { available ->
                val latest = normalizeSpaces(dialogBinding.etUsername.text?.toString().orEmpty())
                    .lowercase(Locale.getDefault())
                if (latest != usernameLower) return@checkUsernameAvailable

                usernameAvailable = available
                dialogBinding.etUsername.parent?.let { parent ->
                    if (parent is com.google.android.material.textfield.TextInputLayout) {
                        parent.helperText = if (available) "Disponible" else "No disponible"
                    }
                }
                if (!available) {
                    dialogBinding.etUsername.error = "Ese usuario ya existe"
                }
                dialogBinding.usernameProgress.visibility = View.GONE
            }
        }

        usernameCheckRunnable = runnable
        usernameCheckHandler.postDelayed(runnable, 500)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        userListener?.remove()
        pinsCountListener?.remove()
        savedCountListener?.remove()
        likesCountListener?.remove()
        _binding = null
    }
}
