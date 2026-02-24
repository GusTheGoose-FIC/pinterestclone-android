package com.example.pinterestclone

import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.example.pinterestclone.data.MobileApi
import com.example.pinterestclone.databinding.FragmentCreateBinding
import com.google.android.material.chip.Chip
import com.google.firebase.auth.FirebaseAuth
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.pinterestclone.adapters.SelectedImagesAdapter

class CreateFragment : Fragment() {

    private var _binding: FragmentCreateBinding? = null
    private val binding get() = _binding!!

    private var imageUri: Uri? = null
    private val imageUris = mutableListOf<Uri>()

    private val auth = FirebaseAuth.getInstance()

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                imageUris.clear()
                imageUris.addAll(uris.take(6))
                imageUri = imageUris.first()
                binding.imagePreview.setImageURI(imageUri)
                selectedAdapter.notifyDataSetChanged()
                updateImageCount()
                updatePreviewCount()
                if (imageUris.size > 1) {
                    Toast.makeText(
                        requireContext(),
                        "Seleccionadas ${imageUris.size} imágenes",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

    private val addMoreLauncher =
        registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                val remaining = 6 - imageUris.size
                if (remaining <= 0) {
                    Toast.makeText(requireContext(), "Máximo 6 imágenes", Toast.LENGTH_SHORT).show()
                    return@registerForActivityResult
                }
                val toAdd = uris.take(remaining)
                imageUris.addAll(toAdd)
                if (imageUri == null && imageUris.isNotEmpty()) {
                    imageUri = imageUris.first()
                }
                selectedAdapter.notifyDataSetChanged()
                updateImageCount()
                updatePreviewCount()
            }
        }

    private lateinit var selectedAdapter: SelectedImagesAdapter
    private var itemTouchHelper: ItemTouchHelper? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentCreateBinding.inflate(inflater, container, false)
        binding.btnSelectImage.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        binding.btnAddMore.setOnClickListener {
            addMoreLauncher.launch("image/*")
        }

        binding.btnUpload.setOnClickListener {
            uploadImage()
        }

        binding.imagePreview.setOnClickListener {
            openFullscreenPreview()
        }

        binding.btnClearImages.setOnClickListener {
            imageUris.clear()
            selectedAdapter.notifyDataSetChanged()
            imageUri = null
            binding.imagePreview.setImageURI(null)
            updateImageCount()
            updatePreviewCount()
        }

        setupSelectedImages()
        updateImageCount()
        updatePreviewCount()

        return binding.root
    }

    private fun uploadImage() {

        val title = binding.etTitle.text.toString().trim()
        val description = binding.etDescription.text.toString().trim()
        val category = getSelectedCategory()

        if (imageUri == null || title.isEmpty()) {
            Toast.makeText(requireContext(), "Selecciona imagen y título", Toast.LENGTH_SHORT).show()
            return
        }

        setUploading(true)
        Toast.makeText(requireContext(), "Subiendo...", Toast.LENGTH_SHORT).show()

        if (compressImageBytes(imageUri!!) == null) {
            setUploading(false)
            Toast.makeText(requireContext(), "No se pudo leer la imagen", Toast.LENGTH_SHORT).show()
            return
        }
        val currentUser = auth.currentUser ?: run {
            setUploading(false)
            Toast.makeText(requireContext(), "Inicia sesión", Toast.LENGTH_SHORT).show()
            return
        }
        val userEmail = currentUser.email.orEmpty()
        if (userEmail.isBlank()) {
            setUploading(false)
            Toast.makeText(requireContext(), "No se encontró el correo de la cuenta", Toast.LENGTH_SHORT).show()
            return
        }

        val pinId = java.util.UUID.randomUUID().toString()
        uploadAllImages(
            pinId = pinId,
            userEmail = userEmail,
            title = title,
            description = description,
            category = category,
            onError = { e ->
                setUploading(false)
                Toast.makeText(
                    requireContext(),
                    "Error al subir: ${e ?: "sin detalle"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    private fun setUploading(uploading: Boolean) {
        binding.progressBar.visibility = if (uploading) View.VISIBLE else View.GONE
        binding.btnUpload.isEnabled = !uploading
        binding.btnSelectImage.isEnabled = !uploading
    }

    private fun compressImageBytes(uri: Uri): ByteArray? {
        val resolver = requireContext().contentResolver

        // First decode bounds
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOptions)
        }

        val maxDim = 1600
        var sampleSize = 1
        val (w, h) = boundsOptions.outWidth to boundsOptions.outHeight
        if (w > 0 && h > 0) {
            var halfW = w / 2
            var halfH = h / 2
            while ((halfW / sampleSize) >= maxDim || (halfH / sampleSize) >= maxDim) {
                sampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val bitmap = resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: return null

        var quality = 90
        var bytes: ByteArray
        val maxBytes = 900 * 1024
        do {
            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
            bytes = output.toByteArray()
            quality -= 8
        } while (bytes.size > maxBytes && quality >= 60)

        bitmap.recycle()

        return bytes
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun getSelectedCategory(): String {
        val chipId = binding.chipGroupCategory.checkedChipId
        if (chipId == View.NO_ID) return ""
        val chip = binding.chipGroupCategory.findViewById<Chip>(chipId)
        return chip.text?.toString().orEmpty()
    }

    private fun uploadAllImages(
        pinId: String,
        userEmail: String,
        title: String,
        description: String,
        category: String,
        onError: (String?) -> Unit
    ) {
        val uris = if (imageUris.isNotEmpty()) imageUris else listOfNotNull(imageUri)
        val uploadedUrls = mutableListOf<String>()

        fun uploadNext(index: Int) {
            if (index >= uris.size) {
                MobileApi.createPin(
                    userEmail = userEmail,
                    title = title,
                    description = description,
                    category = category,
                    imageUrls = uploadedUrls,
                    allowComments = true,
                    onSuccess = {
                        setUploading(false)
                        binding.etTitle.setText("")
                        binding.etDescription.setText("")
                        binding.imagePreview.setImageURI(null)
                        imageUri = null
                        imageUris.clear()
                        Toast.makeText(requireContext(), "Publicado", Toast.LENGTH_SHORT).show()
                    },
                    onError = {
                        setUploading(false)
                        Log.e("CreateFragment", "Backend createPin error: $it")
                        Toast.makeText(
                            requireContext(),
                            "Error al guardar pin: ${it.take(180)}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
                return
            }

            val uri = uris[index]
            val bytes = compressImageBytes(uri)
            if (bytes == null) {
                onError("No se pudo leer la imagen")
                return
            }
            MobileApi.uploadPinImage(
                userEmail = userEmail,
                imageBytes = bytes,
                fileName = "pin-$pinId-$index.jpg",
                onSuccess = { downloadUrl ->
                    uploadedUrls.add(downloadUrl)
                    uploadNext(index + 1)
                },
                onError = { message ->
                    onError(message)
                }
            )
        }

        uploadNext(0)
    }

    private fun setupSelectedImages() {
        selectedAdapter = SelectedImagesAdapter(
            imageUris,
            onRemove = { index ->
                if (index in imageUris.indices) {
                imageUris.removeAt(index)
                selectedAdapter.notifyItemRemoved(index)
                if (imageUris.isNotEmpty()) {
                    imageUri = imageUris.first()
                    binding.imagePreview.setImageURI(imageUri)
                } else {
                    imageUri = null
                    binding.imagePreview.setImageURI(null)
                }
                updateImageCount()
                updatePreviewCount()
            }
        },
            onDragStart = { viewHolder ->
                itemTouchHelper?.startDrag(viewHolder)
            },
            onPreview = { index ->
                if (index in imageUris.indices) {
                    imageUri = imageUris[index]
                    binding.imagePreview.setImageURI(imageUri)
                    updatePreviewCount()
                }
            }
        )
        binding.recyclerSelectedImages.layoutManager =
            LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.recyclerSelectedImages.adapter = selectedAdapter
        binding.recyclerSelectedImages.itemAnimator = null

        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT or ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.adapterPosition
                val to = target.adapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                val item = imageUris.removeAt(from)
                imageUris.add(to, item)
                selectedAdapter.notifyItemMoved(from, to)
                if (imageUris.isNotEmpty()) {
                    imageUri = imageUris.first()
                    binding.imagePreview.setImageURI(imageUri)
                }
                updateImageCount()
                updatePreviewCount()
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper?.attachToRecyclerView(binding.recyclerSelectedImages)
    }

    private fun updateImageCount() {
        binding.textImageCount.text = "${imageUris.size} / 6"
    }

    private fun updatePreviewCount() {
        val total = imageUris.size
        if (total <= 1) {
            binding.textPreviewCount.visibility = View.GONE
            return
        }
        val index = imageUris.indexOf(imageUri).takeIf { it >= 0 } ?: 0
        binding.textPreviewCount.text = "${index + 1} / $total"
        binding.textPreviewCount.visibility = View.VISIBLE
    }

    private fun openFullscreenPreview() {
        if (imageUris.isEmpty()) return
        val images = ArrayList(imageUris.map { it.toString() })
        val index = imageUris.indexOf(imageUri).takeIf { it >= 0 } ?: 0
        FullscreenImagesDialogFragment.newInstance(images, index)
            .show(childFragmentManager, "full_images")
    }
}
