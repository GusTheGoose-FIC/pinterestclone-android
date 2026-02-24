package com.example.pinterestclone

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.pinterestclone.data.MobileApi
import com.example.pinterestclone.databinding.ActivityMainBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()


    override fun onCreate(savedInstanceState: Bundle?) {

        installSplashScreen()
        Thread.sleep(1000)

        super.onCreate(savedInstanceState)

        // Verificar sesión
        if (auth.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        syncProfileWithBackend()

        // Fragment inicial
        loadFragment(HomeFragment())

        binding.bottomNavigation.setOnItemSelectedListener { item ->

            when (item.itemId) {

                R.id.nav_home -> loadFragment(HomeFragment())

                R.id.nav_create -> loadFragment(CreateFragment())

                R.id.nav_profile -> loadFragment(ProfileFragment())
            }

            true
        }
    }

    private fun loadFragment(fragment: androidx.fragment.app.Fragment) {

        supportFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun syncProfileWithBackend() {
        val user = auth.currentUser ?: return
        val email = user.email?.trim().orEmpty()
        if (email.isBlank()) return

        val fallbackName = email.substringBefore("@").ifBlank { "Usuario" }
        firestore.collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { snapshot ->
                val firestoreName = normalizeSpaces(
                    firstNonBlank(
                        snapshot.getString("name").orEmpty(),
                        snapshot.getString("username").orEmpty()
                    )
                )
                val firestoreBio = snapshot.getString("bio").orEmpty().trim().let {
                    if (it.equals("Agrega una bio", ignoreCase = true)) "" else it
                }
                val firestorePhone = snapshot.getString("phone").orEmpty().trim()
                val firestoreAvatar = normalizeRemoteImageUrl(
                    firstNonBlank(
                        snapshot.getString("photoUrl").orEmpty(),
                        snapshot.getString("avatarUrl").orEmpty(),
                        snapshot.getString("profileImageUrl").orEmpty()
                    )
                )
                val firestoreCover = normalizeRemoteImageUrl(
                    firstNonBlank(
                        snapshot.getString("coverUrl").orEmpty(),
                        snapshot.getString("backgroundUrl").orEmpty(),
                        snapshot.getString("bannerUrl").orEmpty(),
                        snapshot.getString("headerUrl").orEmpty()
                    )
                )

                MobileApi.fetchProfileByEmail(
                    email = email,
                    viewerEmail = email,
                    onSuccess = { backend ->
                        val backendName = normalizeSpaces(backend.username)
                        val backendAvatar = normalizeRemoteImageUrl(backend.avatarUrl)
                        val backendCover = normalizeRemoteImageUrl(backend.coverUrl)
                        val backendIsDefault =
                            backendName.isBlank() || backendName.equals(email, ignoreCase = true)

                        syncFirestoreMediaFromBackend(
                            uid = user.uid,
                            backendAvatar = backendAvatar,
                            backendCover = backendCover,
                            firestoreAvatar = firestoreAvatar,
                            firestoreCover = firestoreCover
                        )

                        val targetUsername = when {
                            firestoreName.isNotBlank() &&
                                !firestoreName.equals(email, ignoreCase = true) -> firestoreName
                            !backendIsDefault -> backendName
                            else -> fallbackName
                        }
                        val targetBio = if (firestoreBio.isNotBlank()) firestoreBio else backend.bio
                        val targetPhone = if (firestorePhone.isNotBlank()) firestorePhone else backend.phone

                        val shouldSync =
                            backendName != targetUsername ||
                                backend.bio.trim() != targetBio.trim() ||
                                backend.phone.trim() != targetPhone.trim()
                        if (!shouldSync) return@fetchProfileByEmail

                        MobileApi.updateProfileByEmail(
                            email = email,
                            username = targetUsername,
                            bio = targetBio,
                            phone = targetPhone,
                            actorEmail = email,
                            onSuccess = { },
                            onError = { }
                        )
                    },
                    onError = {
                        val username = if (
                            firestoreName.isNotBlank() &&
                            !firestoreName.equals(email, ignoreCase = true)
                        ) {
                            firestoreName
                        } else {
                            fallbackName
                        }

                        MobileApi.updateProfileByEmail(
                            email = email,
                            username = username,
                            bio = firestoreBio,
                            phone = firestorePhone,
                            avatarUrl = firestoreAvatar.takeIf { it.isNotBlank() },
                            coverUrl = firestoreCover.takeIf { it.isNotBlank() },
                            actorEmail = email,
                            onSuccess = { },
                            onError = { }
                        )
                    }
                )
            }
    }

    private fun syncFirestoreMediaFromBackend(
        uid: String,
        backendAvatar: String,
        backendCover: String,
        firestoreAvatar: String,
        firestoreCover: String
    ) {
        val updates = mutableMapOf<String, Any>()

        if (!firestoreAvatar.equals(backendAvatar, ignoreCase = true)) {
            updates["photoUrl"] = backendAvatar
            updates["avatarUrl"] = backendAvatar
            updates["profileImageUrl"] = backendAvatar
        }
        if (!firestoreCover.equals(backendCover, ignoreCase = true)) {
            updates["coverUrl"] = backendCover
            updates["backgroundUrl"] = backendCover
            updates["bannerUrl"] = backendCover
            updates["headerUrl"] = backendCover
        }

        if (updates.isEmpty()) return

        firestore.collection("users")
            .document(uid)
            .set(updates, SetOptions.merge())
    }

    private fun firstNonBlank(vararg values: String): String {
        return values.firstOrNull { it.isNotBlank() } ?: ""
    }

    private fun normalizeSpaces(value: String): String {
        return value.trim().replace(Regex("\\s+"), " ")
    }

    private fun normalizeRemoteImageUrl(value: String): String {
        val trimmed = value.trim()
        return if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            ""
        }
    }
}
