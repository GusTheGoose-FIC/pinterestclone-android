package com.example.pinterestclone

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.pinterestclone.databinding.ActivityDetailBinding
import com.example.pinterestclone.adapters.ImagePagerAdapter
import com.example.pinterestclone.adapters.RelatedPinAdapter
import com.example.pinterestclone.data.MobileApi
import com.example.pinterestclone.data.MobileComment
import com.example.pinterestclone.data.MobilePinInteractions
import com.example.pinterestclone.models.Pin
import com.example.pinterestclone.models.isBlockedPublication
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class DetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDetailBinding

    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private var isSaved = false
    private var isLiked = false
    private var documentId: String? = null
    private var likeDocumentId: String? = null
    private var pinId: String? = null
    private var pinListener: ListenerRegistration? = null
    private val relatedPins = mutableListOf<Pin>()
    private lateinit var relatedAdapter: RelatedPinAdapter
    private lateinit var pagerAdapter: ImagePagerAdapter
    private var currentImages: List<String> = emptyList()
    private var pagerMediator: TabLayoutMediator? = null
    private var pagerCallback: androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback? = null
    private var pinOwnerUserId: String? = null
    private var pinOwnerEmail: String? = null
    private var isDeletingPin = false
    private var isLaravelSource = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val imageUrl = intent.getStringExtra("imageUrl")
        val imageUrls = intent.getStringArrayListExtra("imageUrls")
        val title = intent.getStringExtra("title")
        val description = intent.getStringExtra("description")
        pinId = intent.getStringExtra("id")

        binding.textDetailTitle.text = title
        val category = intent.getStringExtra("category")
        binding.textDetailCategory.text = category.orEmpty()
        binding.textDetailDescription.text = description
        binding.textAuthorName.text = intent.getStringExtra("userName").orEmpty().ifBlank { "Usuario" }
        pinOwnerUserId = intent.getStringExtra("userId")
        pinOwnerEmail = intent.getStringExtra("userEmail")
        binding.authorContainer.setOnClickListener { openAuthorProfile() }
        updateAuthorProfileState()

        val images = imageUrls?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(imageUrl)
        currentImages = images
        pagerAdapter = ImagePagerAdapter(currentImages)
        binding.pagerImages.adapter = pagerAdapter
        setupDots()
        setupPagerCount()

        setupRelated()

        if (pinId == null) return

        val source = intent.getStringExtra("dataSource").orEmpty()
        isLaravelSource = source.equals("laravel", ignoreCase = true)

        if (isLaravelSource) {
            updateAuthorProfileState()
            setCommentsSectionVisibility(true)
            binding.btnSavePin.visibility = View.VISIBLE
            binding.btnLikePin.visibility = View.VISIBLE
            binding.btnDeletePin.visibility = View.GONE
            val id = pinId!!
            loadPinFromApi(id)

            val userEmail = auth.currentUser?.email.orEmpty()
            setupCommentComposer(id, userEmail)
            loadLaravelComments(id, userEmail)
            if (userEmail.isBlank()) {
                binding.btnSavePin.isEnabled = false
                binding.btnLikePin.isEnabled = false
                binding.btnSavePin.text = "Inicia sesión"
                binding.btnLikePin.text = "Inicia sesión"
            } else {
                loadLaravelInteractions(id, userEmail)
                binding.btnSavePin.setOnClickListener {
                    toggleLaravelSave(id, userEmail)
                }
                binding.btnLikePin.setOnClickListener {
                    toggleLaravelLike(id, userEmail)
                }
                binding.btnDeletePin.setOnClickListener {
                    confirmDeleteLaravel(id, userEmail)
                }
            }
            return
        }

        setCommentsSectionVisibility(false)
        binding.textViewProfileCta.visibility = View.GONE

        val userId = auth.currentUser?.uid
        if (userId.isNullOrBlank()) {
            Toast.makeText(this, "Inicia sesión para ver los detalles", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        documentId = "${userId}_${pinId}"
        likeDocumentId = "${userId}_${pinId}"

        checkIfSaved()
        checkIfLiked()
        attachPinListener()
        loadRelated(category.orEmpty())

        binding.btnSavePin.setOnClickListener {
            toggleSave()
        }

        binding.btnLikePin.setOnClickListener {
            toggleLike()
        }

        binding.btnDeletePin.visibility = View.GONE
        binding.btnDeletePin.setOnClickListener {
            confirmDeletePin()
        }
    }

    private fun checkIfSaved() {

        firestore.collection("saved_pins")
            .document(documentId!!)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists()) {
                    isSaved = true
                    binding.btnSavePin.text = "Guardado"
                } else {
                    isSaved = false
                    binding.btnSavePin.text = "Guardar"
                }
            }
    }

    private fun checkIfLiked() {

        firestore.collection("likes")
            .document(likeDocumentId!!)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists()) {
                    isLiked = true
                    binding.btnLikePin.text = "Te gusta"
                } else {
                    isLiked = false
                    binding.btnLikePin.text = "Me gusta"
                }
            }
    }

    private fun attachPinListener() {
        val id = pinId ?: return
        pinListener = firestore.collection("pins")
            .document(id)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot == null || !snapshot.exists()) {
                    if (!isDeletingPin) {
                        Toast.makeText(this, "Esta publicación ya no existe", Toast.LENGTH_SHORT).show()
                    }
                    finish()
                    return@addSnapshotListener
                }

                val likeCount = snapshot?.getLong("likeCount") ?: 0
                val saveCount = snapshot?.getLong("saveCount") ?: 0
                binding.textStats.text = "$saveCount guardados • $likeCount me gusta"

                pinOwnerUserId = snapshot.getString("userId")
                updateDeleteButtonVisibility()

                val category = snapshot.getString("category").orEmpty()
                val title = snapshot.getString("title").orEmpty()
                val description = snapshot.getString("description").orEmpty()
                val imageUrls = snapshot.get("imageUrls") as? List<*>
                val urls = imageUrls?.mapNotNull { it as? String }.orEmpty()
                if (title.isNotBlank()) binding.textDetailTitle.text = title
                if (description.isNotBlank()) binding.textDetailDescription.text = description
                binding.textDetailCategory.text = category
                if (urls.isNotEmpty() && urls != currentImages) {
                    currentImages = urls
                    pagerAdapter = ImagePagerAdapter(currentImages)
                    binding.pagerImages.adapter = pagerAdapter
                    setupDots()
                    setupPagerCount()
                }
                loadRelated(category)
            }
    }

    private fun loadPinFromApi(id: String) {
        MobileApi.fetchPinDetail(
            pinId = id,
            onSuccess = { response ->
                val pin = response.pin
                binding.textDetailTitle.text = pin.title
                binding.textDetailCategory.text = pin.category
                binding.textDetailDescription.text = pin.description
                binding.textStats.text = "${pin.saveCount} guardados • ${pin.likeCount} me gusta"
                binding.textAuthorName.text = pin.userName.ifBlank { "Usuario" }
                pinOwnerUserId = pin.userId.ifBlank { null }
                pinOwnerEmail = pin.userEmail.ifBlank { null }
                updateAuthorProfileState()

                val urls = pin.imageUrls.ifEmpty {
                    listOfNotNull(pin.imageUrl.takeIf { it.isNotBlank() })
                }
                if (urls.isNotEmpty() && urls != currentImages) {
                    currentImages = urls
                    pagerAdapter = ImagePagerAdapter(currentImages)
                    binding.pagerImages.adapter = pagerAdapter
                    setupDots()
                    setupPagerCount()
                }

                showRelatedPins(
                    response.relatedPins
                        .filter { it.id != id && !it.isBlockedPublication() }
                        .take(12)
                )
            },
            onError = {
                Toast.makeText(this, "No se pudo cargar el pin del servidor", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun loadLaravelInteractions(pinId: String, userEmail: String) {
        MobileApi.fetchPinInteractions(
            pinId = pinId,
            userEmail = userEmail,
            onSuccess = { state ->
                applyInteractionState(state)
            },
            onError = {
                // Si no carga interacción, mantenemos estado base del pin.
            }
        )
    }

    private fun setCommentsSectionVisibility(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        binding.textCommentsTitle.visibility = visibility
        binding.commentsContainer.visibility = visibility
        binding.textNoComments.visibility = if (visible) binding.textNoComments.visibility else View.GONE
        binding.commentInputContainer.visibility = visibility
    }

    private fun updateAuthorProfileState() {
        val canOpenProfile = isLaravelSource &&
            (!pinOwnerUserId.isNullOrBlank() || !pinOwnerEmail.isNullOrBlank())

        binding.authorContainer.isEnabled = canOpenProfile
        binding.authorContainer.alpha = if (canOpenProfile) 1f else 0.65f
        binding.textViewProfileCta.visibility = if (canOpenProfile) View.VISIBLE else View.GONE
    }

    private fun openAuthorProfile() {
        if (!isLaravelSource) return
        if (pinOwnerUserId.isNullOrBlank() && pinOwnerEmail.isNullOrBlank()) return

        val intent = Intent(this, UserProfileActivity::class.java)
        pinOwnerUserId?.takeIf { it.isNotBlank() }?.let {
            intent.putExtra("profileUserId", it)
        }
        pinOwnerEmail?.takeIf { it.isNotBlank() }?.let {
            intent.putExtra("profileEmail", it)
        }
        startActivity(intent)
    }

    private fun setupCommentComposer(pinId: String, userEmail: String) {
        if (userEmail.isBlank()) {
            binding.editCommentInput.isEnabled = false
            binding.btnSendComment.isEnabled = false
            binding.editCommentInput.hint = "Inicia sesión para comentar"
            return
        }

        binding.editCommentInput.isEnabled = true
        binding.btnSendComment.isEnabled = true
        binding.editCommentInput.hint = "Escribe un comentario"

        binding.btnSendComment.setOnClickListener {
            val content = binding.editCommentInput.text?.toString().orEmpty().trim()
            if (content.isBlank()) return@setOnClickListener

            binding.btnSendComment.isEnabled = false
            MobileApi.createPinComment(
                pinId = pinId,
                userEmail = userEmail,
                content = content,
                onSuccess = {
                    binding.editCommentInput.setText("")
                    loadLaravelComments(pinId, userEmail)
                    binding.btnSendComment.isEnabled = true
                },
                onError = {
                    binding.btnSendComment.isEnabled = true
                    Toast.makeText(this, "No se pudo publicar el comentario", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    private fun loadLaravelComments(pinId: String, userEmail: String) {
        MobileApi.fetchPinComments(
            pinId = pinId,
            userEmail = userEmail,
            onSuccess = { comments ->
                renderComments(comments, pinId, userEmail)
            },
            onError = {
                binding.commentsContainer.removeAllViews()
                binding.textNoComments.text = "No se pudieron cargar los comentarios"
                binding.textNoComments.visibility = View.VISIBLE
            }
        )
    }

    private fun renderComments(comments: List<MobileComment>, pinId: String, userEmail: String) {
        binding.commentsContainer.removeAllViews()
        if (comments.isEmpty()) {
            binding.textNoComments.text = "Sin comentarios todavía"
            binding.textNoComments.visibility = View.VISIBLE
            return
        }

        binding.textNoComments.visibility = View.GONE
        comments.forEach { comment ->
            appendCommentView(comment, level = 0, pinId = pinId, userEmail = userEmail)
        }
    }

    private fun appendCommentView(comment: MobileComment, level: Int, pinId: String, userEmail: String) {
        val row = LayoutInflater.from(this)
            .inflate(R.layout.item_detail_comment, binding.commentsContainer, false)

        val rowParams = row.layoutParams as LinearLayout.LayoutParams
        rowParams.marginStart = dpToPx((level * 16).coerceAtMost(56))
        row.layoutParams = rowParams

        val initialView = row.findViewById<TextView>(R.id.textCommentInitial)
        val userView = row.findViewById<TextView>(R.id.textCommentUser)
        val dateView = row.findViewById<TextView>(R.id.textCommentDate)
        val contentView = row.findViewById<TextView>(R.id.textCommentContent)
        val deleteView = row.findViewById<TextView>(R.id.textDeleteComment)

        initialView.text = comment.userInitial.ifBlank { "U" }.take(1)
        userView.text = comment.userName.ifBlank { "Usuario" }
        dateView.text = comment.createdAt
        contentView.text = comment.content

        if (comment.canDelete && userEmail.isNotBlank()) {
            deleteView.visibility = View.VISIBLE
            deleteView.setOnClickListener {
                confirmDeleteComment(pinId, comment.id, userEmail)
            }
        } else {
            deleteView.visibility = View.GONE
        }

        binding.commentsContainer.addView(row)
        comment.replies.forEach { reply ->
            appendCommentView(reply, level + 1, pinId, userEmail)
        }
    }

    private fun confirmDeleteComment(pinId: String, commentId: String, userEmail: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Eliminar comentario")
            .setMessage("Esta acción no se puede deshacer.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ ->
                MobileApi.deletePinComment(
                    pinId = pinId,
                    commentId = commentId,
                    userEmail = userEmail,
                    onSuccess = {
                        loadLaravelComments(pinId, userEmail)
                    },
                    onError = {
                        Toast.makeText(this, "No se pudo eliminar el comentario", Toast.LENGTH_SHORT).show()
                    }
                )
            }
            .show()
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun toggleLaravelLike(pinId: String, userEmail: String) {
        binding.btnLikePin.isEnabled = false
        MobileApi.setLike(
            pinId = pinId,
            userEmail = userEmail,
            liked = !isLiked,
            onSuccess = { state ->
                applyInteractionState(state)
                binding.btnLikePin.isEnabled = true
            },
            onError = {
                binding.btnLikePin.isEnabled = true
                Toast.makeText(this, "No se pudo actualizar Me gusta", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun toggleLaravelSave(pinId: String, userEmail: String) {
        binding.btnSavePin.isEnabled = false
        MobileApi.setSaved(
            pinId = pinId,
            userEmail = userEmail,
            saved = !isSaved,
            onSuccess = { state ->
                applyInteractionState(state)
                binding.btnSavePin.isEnabled = true
            },
            onError = {
                binding.btnSavePin.isEnabled = true
                Toast.makeText(this, "No se pudo actualizar Guardado", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun applyInteractionState(state: MobilePinInteractions) {
        isLiked = state.liked
        isSaved = state.saved

        binding.btnLikePin.text = if (isLiked) "Te gusta" else "Me gusta"
        binding.btnSavePin.text = if (isSaved) "Guardado" else "Guardar"
        binding.textStats.text = "${state.saveCount} guardados • ${state.likeCount} me gusta"
        binding.btnDeletePin.visibility = if (state.canDelete) View.VISIBLE else View.GONE
    }

    private fun confirmDeleteLaravel(pinId: String, userEmail: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Eliminar publicación")
            .setMessage("Esta acción no se puede deshacer.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ ->
                deleteLaravelPin(pinId, userEmail)
            }
            .show()
    }

    private fun deleteLaravelPin(pinId: String, userEmail: String) {
        setDeleteLoading(true)
        MobileApi.deletePin(
            pinId = pinId,
            userEmail = userEmail,
            onSuccess = {
                setDeleteLoading(false)
                Toast.makeText(this, "Publicación eliminada", Toast.LENGTH_SHORT).show()
                finish()
            },
            onError = {
                setDeleteLoading(false)
                Toast.makeText(this, "No se pudo eliminar la publicación", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun updateDeleteButtonVisibility() {
        binding.btnDeletePin.visibility = if (isCurrentUserOwner()) View.VISIBLE else View.GONE
    }

    private fun isCurrentUserOwner(): Boolean {
        val currentUserId = auth.currentUser?.uid.orEmpty()
        return currentUserId.isNotBlank() && currentUserId == pinOwnerUserId
    }

    private fun confirmDeletePin() {
        if (!isCurrentUserOwner()) {
            Toast.makeText(this, "Solo el dueño puede eliminar esta publicación", Toast.LENGTH_SHORT).show()
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Eliminar publicación")
            .setMessage("Esta acción no se puede deshacer.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ ->
                deletePinIfOwner()
            }
            .show()
    }

    private fun setDeleteLoading(loading: Boolean) {
        binding.btnDeletePin.isEnabled = !loading
        binding.btnDeletePin.text = if (loading) "Eliminando..." else "Eliminar publicación"
    }

    private fun deletePinIfOwner() {
        val id = pinId ?: return
        val currentUserId = auth.currentUser?.uid
        if (currentUserId.isNullOrBlank()) {
            Toast.makeText(this, "Inicia sesión para eliminar", Toast.LENGTH_SHORT).show()
            return
        }
        if (pinOwnerUserId != null && pinOwnerUserId != currentUserId) {
            Toast.makeText(this, "No tienes permisos para eliminar este pin", Toast.LENGTH_SHORT).show()
            return
        }

        isDeletingPin = true
        setDeleteLoading(true)

        firestore.collection("pins")
            .document(id)
            .get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    Toast.makeText(this, "La publicación ya fue eliminada", Toast.LENGTH_SHORT).show()
                    finish()
                    return@addOnSuccessListener
                }

                val ownerFromServer = snapshot.getString("userId")
                if (ownerFromServer != currentUserId) {
                    isDeletingPin = false
                    setDeleteLoading(false)
                    updateDeleteButtonVisibility()
                    Toast.makeText(this, "No tienes permisos para eliminar este pin", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                deletePinAndRelations(id)
            }
            .addOnFailureListener {
                isDeletingPin = false
                setDeleteLoading(false)
                Toast.makeText(this, "Error validando permisos", Toast.LENGTH_SHORT).show()
            }
    }

    private fun deletePinAndRelations(id: String) {
        firestore.collection("saved_pins")
            .whereEqualTo("pinId", id)
            .get()
            .addOnSuccessListener { savedDocs ->
                firestore.collection("likes")
                    .whereEqualTo("pinId", id)
                    .get()
                    .addOnSuccessListener { likesDocs ->
                        val batch = firestore.batch()
                        batch.delete(firestore.collection("pins").document(id))
                        savedDocs.documents.forEach { doc ->
                            batch.delete(doc.reference)
                        }
                        likesDocs.documents.forEach { doc ->
                            batch.delete(doc.reference)
                        }

                        batch.commit()
                            .addOnSuccessListener {
                                Toast.makeText(this, "Publicación eliminada", Toast.LENGTH_SHORT).show()
                                finish()
                            }
                            .addOnFailureListener {
                                isDeletingPin = false
                                setDeleteLoading(false)
                                Toast.makeText(this, "Error al eliminar publicación", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .addOnFailureListener {
                        isDeletingPin = false
                        setDeleteLoading(false)
                        Toast.makeText(this, "Error al eliminar likes del pin", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener {
                isDeletingPin = false
                setDeleteLoading(false)
                Toast.makeText(this, "Error al eliminar guardados del pin", Toast.LENGTH_SHORT).show()
            }
    }

    private fun toggleSave() {

        if (isSaved) {
            // 💔 Desguardar
            firestore.collection("saved_pins")
                .document(documentId!!)
                .delete()
                .addOnSuccessListener {
                    isSaved = false
                    binding.btnSavePin.text = "Guardar"
                    updateSaveCount(-1)
                    Toast.makeText(this, "Pin eliminado", Toast.LENGTH_SHORT).show()
                }

        } else {
            // ❤️ Guardar
            val saveData = hashMapOf(
                "userId" to auth.currentUser!!.uid,
                "pinId" to pinId
            )

            firestore.collection("saved_pins")
                .document(documentId!!)
                .set(saveData)
                .addOnSuccessListener {
                    isSaved = true
                    binding.btnSavePin.text = "Guardado"
                    updateSaveCount(1)
                    Toast.makeText(this, "Pin guardado", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun toggleLike() {
        if (isLiked) {
            firestore.collection("likes")
                .document(likeDocumentId!!)
                .delete()
                .addOnSuccessListener {
                    isLiked = false
                    binding.btnLikePin.text = "Me gusta"
                    updateLikeCount(-1)
                }
        } else {
            val likeData = hashMapOf(
                "userId" to auth.currentUser!!.uid,
                "pinId" to pinId
            )
            firestore.collection("likes")
                .document(likeDocumentId!!)
                .set(likeData)
                .addOnSuccessListener {
                    isLiked = true
                    binding.btnLikePin.text = "Te gusta"
                    updateLikeCount(1)
                }
        }
    }

    private fun updateSaveCount(delta: Long) {
        val id = pinId ?: return
        firestore.collection("pins")
            .document(id)
            .update("saveCount", FieldValue.increment(delta))
    }

    private fun updateLikeCount(delta: Long) {
        val id = pinId ?: return
        firestore.collection("pins")
            .document(id)
            .update("likeCount", FieldValue.increment(delta))
    }

    private fun setupRelated() {
        relatedAdapter = RelatedPinAdapter(relatedPins)
        binding.recyclerRelated.adapter = relatedAdapter
        binding.recyclerRelated.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.recyclerRelated.setPadding(16, 0, 16, 0)
        binding.recyclerRelated.clipToPadding = false
        binding.recyclerRelated.itemAnimator = null
    }

    private fun loadRelated(category: String) {
        val id = pinId ?: return

        val query = if (category.isNotBlank()) {
            firestore.collection("pins")
                .whereEqualTo("category", category)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(30)
        } else {
            firestore.collection("pins")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(30)
        }

        query.get()
            .addOnSuccessListener { snapshots ->
                val pins = snapshots.documents
                    .mapNotNull { it.toObject(Pin::class.java) }
                    .filter { it.id != id && !it.isBlockedPublication() }
                    .take(12)
                showRelatedPins(pins)
            }
    }

    private fun showRelatedPins(pins: List<Pin>) {
        relatedPins.clear()
        relatedPins.addAll(pins)

        binding.textRelatedTitle.visibility =
            if (relatedPins.isEmpty()) View.GONE else View.VISIBLE
        binding.recyclerRelated.visibility =
            if (relatedPins.isEmpty()) View.GONE else View.VISIBLE

        relatedAdapter.notifyDataSetChanged()
    }

    private fun setupDots() {
        pagerMediator?.detach()
        pagerMediator = TabLayoutMediator(binding.dotsIndicator, binding.pagerImages) { _, _ -> }
        pagerMediator?.attach()
        binding.dotsIndicator.visibility =
            if (currentImages.size <= 1) View.GONE else View.VISIBLE
    }

    private fun setupPagerCount() {
        pagerCallback?.let { binding.pagerImages.unregisterOnPageChangeCallback(it) }

        fun updateCount(position: Int) {
            val total = currentImages.size
            binding.textPagerCount.text = "${position + 1} / $total"
            binding.textPagerCount.visibility = if (total <= 1) View.GONE else View.VISIBLE
        }

        val callback = object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateCount(position)
            }
        }
        pagerCallback = callback
        binding.pagerImages.registerOnPageChangeCallback(callback)
        updateCount(binding.pagerImages.currentItem)
    }

    override fun onDestroy() {
        pinListener?.remove()
        pagerMediator?.detach()
        pagerCallback?.let { binding.pagerImages.unregisterOnPageChangeCallback(it) }
        super.onDestroy()
    }
}
