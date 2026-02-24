package com.example.pinterestclone

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.addTextChangedListener
import com.example.pinterestclone.databinding.ActivityPasswordBinding
import com.google.firebase.auth.FirebaseAuth

class PasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPasswordBinding
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()

        setupListeners()
    }

    private fun setupListeners() {
        binding.etEmail.addTextChangedListener { validateFields() }

        binding.btnReset.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            if (!validateInput(email)) return@setOnClickListener
            sendReset(email)
        }

        binding.tvBackToLogin.setOnClickListener {
            finish()
        }
    }

    private fun validateFields() {
        binding.btnReset.isEnabled = binding.etEmail.text!!.isNotEmpty()
    }

    private fun validateInput(email: String): Boolean {
        binding.emailLayout.error = null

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

    private fun sendReset(email: String) {
        binding.progressBar.visibility = View.VISIBLE
        binding.btnReset.isEnabled = false

        auth.sendPasswordResetEmail(email)
            .addOnCompleteListener { task ->
                binding.progressBar.visibility = View.GONE
                binding.btnReset.isEnabled = true

                if (task.isSuccessful) {
                    Toast.makeText(this, "Revisa tu correo", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    binding.emailLayout.error = task.exception?.message
                }
            }
    }
}
