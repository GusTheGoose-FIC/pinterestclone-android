package com.example.pinterestclone

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.addTextChangedListener
import com.example.pinterestclone.databinding.ActivityRegisterBinding
import com.example.pinterestclone.data.MobileApi
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var auth: FirebaseAuth
    private val firestore = FirebaseFirestore.getInstance()
    private val usernameCheckHandler = Handler(Looper.getMainLooper())
    private var usernameCheckRunnable: Runnable? = null
    private var usernameAvailable: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()

        setupListeners()
    }

    private fun setupListeners() {

        binding.tvLogin.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            finish()
        }

        binding.etUsername.addTextChangedListener {
            binding.usernameLayout.error = null
            usernameAvailable = null
            updateHelperTexts()
            updateRegisterEnabled()
        }
        binding.etAge.addTextChangedListener {
            binding.ageLayout.error = null
            updateHelperTexts()
            updateRegisterEnabled()
        }
        binding.etLocation.addTextChangedListener {
            binding.locationLayout.error = null
            updateHelperTexts()
            updateRegisterEnabled()
        }
        binding.etEmail.addTextChangedListener {
            binding.emailLayout.error = null
            updateHelperTexts()
            updateRegisterEnabled()
        }
        binding.etPassword.addTextChangedListener {
            binding.passwordLayout.error = null
            updateHelperTexts()
            updateRegisterEnabled()
        }
        binding.etConfirmPassword.addTextChangedListener {
            binding.confirmPasswordLayout.error = null
            updateHelperTexts()
            updateRegisterEnabled()
        }

        binding.etUsername.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateUsername()
        }
        binding.etAge.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateAge()
        }
        binding.etLocation.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateLocation()
        }
        binding.etEmail.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateEmail()
        }
        binding.etPassword.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validatePassword()
        }
        binding.etConfirmPassword.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateConfirmPassword()
        }

        updateRegisterEnabled()
        updateHelperTexts()

        binding.btnRegister.setOnClickListener {

            animateButton(it)

            val username = normalizeSpaces(binding.etUsername.text.toString())
            val ageText = binding.etAge.text.toString().trim()
            val location = binding.etLocation.text.toString().trim()
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()
            val confirm = binding.etConfirmPassword.text.toString().trim()

            if (!validateInput(username, ageText, location, email, password, confirm)) return@setOnClickListener

            val age = ageText.toIntOrNull() ?: 0
            checkUsernameAvailable(username) { available ->
                if (available) {
                    registerUser(username, age, location, email, password)
                }
            }
        }
    }

    private fun updateRegisterEnabled() {
        binding.btnRegister.isEnabled = isRegisterValid()
    }

    private fun validateInput(
        username: String,
        ageText: String,
        location: String,
        email: String,
        password: String,
        confirm: String
    ): Boolean {

        if (!validateUsername()) return false
        if (!validateAge()) return false
        if (!validateLocation()) return false
        if (!validateEmail()) return false
        if (!validatePassword()) return false
        if (!validateConfirmPassword()) return false

        return true
    }

    private fun checkUsernameAvailable(username: String, onResult: (Boolean) -> Unit) {
        val usernameLower = username.lowercase(Locale.getDefault())

        binding.progressBar.visibility = View.VISIBLE
        binding.btnRegister.isEnabled = false

        firestore.collection("users")
            .whereEqualTo("usernameLower", usernameLower)
            .limit(1)
            .get()
            .addOnSuccessListener { snapshot ->
                binding.progressBar.visibility = View.GONE
                binding.btnRegister.isEnabled = true

                if (snapshot != null && !snapshot.isEmpty) {
                    binding.usernameLayout.error = "Ese usuario ya existe"
                    onResult(false)
                } else {
                    onResult(true)
                }
            }
            .addOnFailureListener {
                binding.progressBar.visibility = View.GONE
                binding.btnRegister.isEnabled = true
                Toast.makeText(this, "Error validando usuario", Toast.LENGTH_SHORT).show()
                onResult(false)
            }
    }

    private fun registerUser(username: String, age: Int, location: String, email: String, password: String) {


        binding.progressBar.visibility = View.VISIBLE
        binding.btnRegister.isEnabled = false

        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->

                binding.progressBar.visibility = View.GONE
                binding.btnRegister.isEnabled = true

                if (task.isSuccessful) {

                    val uid = auth.currentUser?.uid
                    if (uid == null) {
                        goToMain()
                        return@addOnCompleteListener
                    }

                    val data = hashMapOf(
                        "name" to username,
                        "username" to username,
                        "usernameLower" to username.lowercase(Locale.getDefault()),
                        "age" to age,
                        "location" to location,
                        "bio" to "",
                        "email" to email,
                        "createdAt" to System.currentTimeMillis()
                    )

                    firestore.collection("users")
                        .document(uid)
                        .set(data)
                        .addOnSuccessListener {
                            // Sincroniza el perfil recién creado con el backend web (Laravel).
                            MobileApi.updateProfileByEmail(
                                email = email,
                                username = username,
                                bio = "",
                                phone = "",
                                actorEmail = email,
                                onSuccess = {
                                    goToMain()
                                },
                                onError = {
                                    goToMain()
                                }
                            )
                        }
                        .addOnFailureListener {
                            Toast.makeText(this, "Cuenta creada, pero no se guardó el perfil", Toast.LENGTH_LONG).show()
                            MobileApi.updateProfileByEmail(
                                email = email,
                                username = username,
                                bio = "",
                                phone = "",
                                actorEmail = email,
                                onSuccess = {
                                    goToMain()
                                },
                                onError = {
                                    goToMain()
                                }
                            )
                        }

                } else {
                    binding.emailLayout.error = task.exception?.message
                }
            }
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    private fun normalizeSpaces(value: String): String {
        return value.trim().replace(Regex("\\s+"), " ")
    }

    private fun validateUsername(): Boolean {
        binding.usernameLayout.error = null
        val username = normalizeSpaces(binding.etUsername.text?.toString().orEmpty())
        if (username.isBlank()) {
            binding.usernameLayout.error = "Ingresa un nombre de usuario"
            return false
        }
        if (username.length < 4) {
            binding.usernameLayout.error = "Mínimo 4 caracteres"
            return false
        }
        if (username.length > 24) {
            binding.usernameLayout.error = "Máximo 24 caracteres"
            return false
        }
        if (username.all { it.isDigit() }) {
            binding.usernameLayout.error = "No puede ser solo números"
            return false
        }
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        if (email.isNotBlank() && username.equals(email, ignoreCase = true)) {
            binding.usernameLayout.error = "No puede ser igual al correo"
            return false
        }
        return true
    }

    private fun validateAge(): Boolean {
        binding.ageLayout.error = null
        val ageText = binding.etAge.text?.toString()?.trim().orEmpty()
        if (ageText.isBlank()) {
            binding.ageLayout.error = "Ingresa tu edad"
            return false
        }
        val age = ageText.toIntOrNull()
        if (age == null || age < 13 || age > 120) {
            binding.ageLayout.error = "Edad válida (13 - 120)"
            return false
        }
        return true
    }

    private fun validateLocation(): Boolean {
        binding.locationLayout.error = null
        val location = binding.etLocation.text?.toString()?.trim().orEmpty()
        if (location.isBlank() || location.length < 2) {
            binding.locationLayout.error = "Ingresa tu ciudad"
            return false
        }
        return true
    }

    private fun validateEmail(): Boolean {
        binding.emailLayout.error = null
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        if (email.isEmpty()) {
            binding.emailLayout.error = "Ingresa tu correo"
            return false
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.emailLayout.error = "Correo inválido"
            return false
        }
        return true
    }

    private fun validatePassword(): Boolean {
        binding.passwordLayout.error = null
        val password = binding.etPassword.text?.toString()?.trim().orEmpty()
        if (password.length < 6) {
            binding.passwordLayout.error = "Mínimo 6 caracteres"
            return false
        }
        if (!password.any { it.isDigit() }) {
            binding.passwordLayout.error = "Debe contener al menos un número"
            return false
        }
        return true
    }

    private fun validateConfirmPassword(): Boolean {
        binding.confirmPasswordLayout.error = null
        val password = binding.etPassword.text?.toString()?.trim().orEmpty()
        val confirm = binding.etConfirmPassword.text?.toString()?.trim().orEmpty()
        if (password != confirm) {
            binding.confirmPasswordLayout.error = "Las contraseñas no coinciden"
            return false
        }
        return true
    }

    private fun isRegisterValid(): Boolean {
        val username = normalizeSpaces(binding.etUsername.text?.toString().orEmpty())
        if (username.isBlank() || username.length < 4 || username.length > 24) return false
        if (username.all { it.isDigit() }) return false
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        if (email.isNotBlank() && username.equals(email, ignoreCase = true)) return false
        if (usernameAvailable == false) return false

        val ageText = binding.etAge.text?.toString()?.trim().orEmpty()
        val age = ageText.toIntOrNull() ?: return false
        if (age < 13 || age > 120) return false

        val location = binding.etLocation.text?.toString()?.trim().orEmpty()
        if (location.isBlank() || location.length < 2) return false

        if (email.isBlank()) return false
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) return false

        val password = binding.etPassword.text?.toString()?.trim().orEmpty()
        if (password.length < 6) return false
        if (!password.any { it.isDigit() }) return false

        val confirm = binding.etConfirmPassword.text?.toString()?.trim().orEmpty()
        if (password != confirm) return false

        return true
    }

    private fun updateHelperTexts() {
        val username = normalizeSpaces(binding.etUsername.text?.toString().orEmpty())
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        binding.usernameLayout.helperText = when {
            username.isBlank() -> "4 - 24 caracteres"
            username.length < 4 -> "Mínimo 4 caracteres"
            username.length > 24 -> "Máximo 24 caracteres"
            username.all { it.isDigit() } -> "No puede ser solo números"
            email.isNotBlank() && username.equals(email, ignoreCase = true) -> "No puede ser igual al correo"
            else -> "Verificando..."
        }

        if (username.isNotBlank() &&
            username.length in 4..24 &&
            !username.all { it.isDigit() } &&
            !(email.isNotBlank() && username.equals(email, ignoreCase = true))
        ) {
            scheduleUsernameCheck(username.lowercase(Locale.getDefault()))
        } else {
            showUsernameChecking(false)
        }

        val ageText = binding.etAge.text?.toString()?.trim().orEmpty()
        val age = ageText.toIntOrNull()
        binding.ageLayout.helperText = when {
            ageText.isBlank() -> "13 - 120"
            age == null || age < 13 || age > 120 -> "Edad válida (13 - 120)"
            else -> null
        }

        val location = binding.etLocation.text?.toString()?.trim().orEmpty()
        binding.locationLayout.helperText = when {
            location.isBlank() -> "Ciudad o país"
            location.length < 2 -> "Mínimo 2 caracteres"
            else -> null
        }

        binding.emailLayout.helperText = when {
            email.isBlank() -> "Correo válido"
            !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Correo inválido"
            else -> null
        }

        val password = binding.etPassword.text?.toString()?.trim().orEmpty()
        binding.passwordLayout.helperText = when {
            password.isBlank() -> "6+ caracteres y 1 número"
            password.length < 6 -> "Mínimo 6 caracteres"
            !password.any { it.isDigit() } -> "Debe contener al menos un número"
            else -> null
        }

        val confirm = binding.etConfirmPassword.text?.toString()?.trim().orEmpty()
        binding.confirmPasswordLayout.helperText = when {
            confirm.isBlank() -> "Debe coincidir"
            password != confirm -> "Las contraseñas no coinciden"
            else -> null
        }
    }

    private fun scheduleUsernameCheck(usernameLower: String) {
        usernameCheckRunnable?.let { usernameCheckHandler.removeCallbacks(it) }

        showUsernameChecking(true)

        val runnable = Runnable {
            checkUsernameAvailable(usernameLower) { available ->
                val latest = normalizeSpaces(binding.etUsername.text?.toString().orEmpty())
                    .lowercase(Locale.getDefault())
                if (latest != usernameLower) return@checkUsernameAvailable

                usernameAvailable = available
                binding.usernameLayout.helperText = if (available) "Disponible" else "No disponible"
                if (!available) {
                    binding.usernameLayout.error = "Ese usuario ya existe"
                }
                showUsernameChecking(false)
                updateRegisterEnabled()
            }
        }

        usernameCheckRunnable = runnable
        usernameCheckHandler.postDelayed(runnable, 500)
    }

    private fun showUsernameChecking(show: Boolean) {
        binding.usernameProgress.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun animateButton(view: View) {
        view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).duration = 100
            }
    }
}
