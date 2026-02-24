package com.example.pinterestclone

import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.pinterestclone.data.MobileApi
import com.google.firebase.auth.FirebaseAuth
import okhttp3.*
import org.json.JSONObject
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody

class CreatePinActivity : AppCompatActivity() {

    private lateinit var imagePreview: ImageView
    private lateinit var btnSelectImage: Button
    private lateinit var btnUpload: Button
    private lateinit var etTitle: EditText
    private lateinit var etDescription: EditText

    private var imageUri: Uri? = null

    private val auth = FirebaseAuth.getInstance()

    private val cloudName = "dfpequnlb"
    private val uploadPreset = "pinterest_clone"

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                imageUri = uri
                imagePreview.setImageURI(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_pin)

        imagePreview = findViewById(R.id.imagePreview)
        btnSelectImage = findViewById(R.id.btnSelectImage)
        btnUpload = findViewById(R.id.btnUpload)
        etTitle = findViewById(R.id.etTitle)
        etDescription = findViewById(R.id.etDescription)

        btnSelectImage.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        btnUpload.setOnClickListener {
            uploadImageToCloudinary()
        }
    }

    private fun uploadImageToCloudinary() {

        val title = etTitle.text.toString().trim()
        val description = etDescription.text.toString().trim()

        if (imageUri == null || title.isEmpty()) {
            Toast.makeText(this, "Selecciona imagen y título", Toast.LENGTH_SHORT).show()
            return
        }

        val inputStream = contentResolver.openInputStream(imageUri!!)
        val bytes = inputStream!!.readBytes()

        val client = OkHttpClient()

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "image.jpg",
                bytes.toRequestBody("image/*".toMediaTypeOrNull())
            )
            .addFormDataPart("upload_preset", uploadPreset)
            .build()

        val request = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$cloudName/image/upload")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@CreatePinActivity, "Error subiendo imagen", Toast.LENGTH_SHORT).show()
                }
                Log.e("CloudinaryError", e.message ?: "Error")
            }

            override fun onResponse(call: Call, response: Response) {

                if (!response.isSuccessful) {
                    runOnUiThread {
                        Toast.makeText(this@CreatePinActivity, "Error en respuesta Cloudinary", Toast.LENGTH_SHORT).show()
                    }
                    return
                }

                val responseData = response.body?.string()
                val json = JSONObject(responseData!!)
                val imageUrl = json.getString("secure_url")

                runOnUiThread {
                    publishPinOnBackend(imageUrl, title, description)
                }
            }
        })
    }

    private fun publishPinOnBackend(imageUrl: String, title: String, description: String) {
        val email = auth.currentUser?.email.orEmpty()
        if (email.isBlank()) {
            Toast.makeText(this, "No se encontró el correo del usuario", Toast.LENGTH_SHORT).show()
            return
        }

        MobileApi.createPin(
            userEmail = email,
            title = title,
            description = description,
            category = "",
            imageUrls = listOf(imageUrl),
            onSuccess = {
                Toast.makeText(this, "Pin publicado correctamente", Toast.LENGTH_SHORT).show()
                finish()
            },
            onError = {
                Toast.makeText(this, "Error backend: ${it.take(180)}", Toast.LENGTH_LONG).show()
                Log.e("BackendError", it)
            }
        )
    }
}
