package com.example.pinterestclone.data

import android.os.Handler
import android.os.Looper
import com.example.pinterestclone.BuildConfig
import com.example.pinterestclone.models.Pin
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class MobilePinDetailResponse(
    val pin: Pin,
    val relatedPins: List<Pin>
)

data class MobileProfile(
    val id: String,
    val email: String,
    val username: String,
    val bio: String,
    val phone: String,
    val avatarUrl: String,
    val coverUrl: String,
    val pinsCount: Long,
    val likesCount: Long,
    val savedCount: Long,
    val followersCount: Long,
    val followingCount: Long,
    val canEdit: Boolean
)

data class MobilePinInteractions(
    val pinId: String,
    val liked: Boolean,
    val saved: Boolean,
    val likeCount: Long,
    val saveCount: Long,
    val canDelete: Boolean
)

data class MobileComment(
    val id: String,
    val content: String,
    val userId: String,
    val userName: String,
    val userInitial: String,
    val createdAt: String,
    val canDelete: Boolean,
    val replies: List<MobileComment> = emptyList()
)

object MobileApi {
    private val client = OkHttpClient()

    fun fetchPins(
        query: String = "",
        category: String = "",
        userId: String = "",
        userEmail: String = "",
        limit: Int = 120,
        onSuccess: (List<Pin>) -> Unit,
        onError: (String) -> Unit
    ) {
        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addQueryParameter("limit", limit.coerceIn(1, 200).toString())
            .apply {
                if (query.isNotBlank()) addQueryParameter("q", query)
                if (category.isNotBlank()) addQueryParameter("category", category)
                if (userId.isNotBlank()) addQueryParameter("user_id", userId)
                if (userEmail.isNotBlank()) addQueryParameter("user_email", userEmail)
            }
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess = { root ->
            val data = root.optJSONArray("data") ?: JSONArray()
            onSuccess(parsePins(data))
        }, onError = onError))
    }

    fun fetchPinDetail(
        pinId: String,
        onSuccess: (MobilePinDetailResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment(pinId)
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess = { root ->
            val pinJson = root.optJSONObject("data")
            if (pinJson == null) {
                onError("Pin no encontrado")
            } else {
                val related = parsePins(root.optJSONArray("related") ?: JSONArray())
                val pin = parsePin(pinJson)
                onSuccess(MobilePinDetailResponse(pin = pin, relatedPins = related))
            }
        }, onError = onError))
    }

    fun fetchSavedPins(
        userEmail: String,
        onSuccess: (List<Pin>) -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("saved-pins")
            .addQueryParameter("user_email", email)
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess = { root ->
            val data = root.optJSONArray("data") ?: JSONArray()
            onSuccess(parsePins(data))
        }, onError = onError))
    }

    fun fetchProfileByEmail(
        email: String,
        viewerEmail: String = "",
        onSuccess: (MobileProfile) -> Unit,
        onError: (String) -> Unit
    ) {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) {
            onError("Correo vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("profiles")
            .addPathSegment("by-email")
            .addQueryParameter("email", trimmed)
            .apply {
                if (viewerEmail.isNotBlank()) {
                    addQueryParameter("viewer_email", viewerEmail.trim())
                }
            }
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess = { root ->
            val data = root.optJSONObject("data")
            if (data == null) {
                onError("Perfil no encontrado")
            } else {
                onSuccess(parseProfile(data))
            }
        }, onError = onError))
    }

    fun fetchProfileById(
        userId: String,
        viewerEmail: String = "",
        onSuccess: (MobileProfile) -> Unit,
        onError: (String) -> Unit
    ) {
        val trimmedUserId = userId.trim()
        if (trimmedUserId.isEmpty()) {
            onError("Usuario inválido")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("profiles")
            .addPathSegment(trimmedUserId)
            .apply {
                if (viewerEmail.isNotBlank()) {
                    addQueryParameter("viewer_email", viewerEmail.trim())
                }
            }
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess = { root ->
            val data = root.optJSONObject("data")
            if (data == null) {
                onError("Perfil no encontrado")
            } else {
                onSuccess(parseProfile(data))
            }
        }, onError = onError))
    }

    fun updateProfileByEmail(
        email: String,
        username: String,
        bio: String,
        phone: String,
        avatarUrl: String? = null,
        coverUrl: String? = null,
        actorEmail: String = email,
        onSuccess: (MobileProfile) -> Unit,
        onError: (String) -> Unit
    ) {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) {
            onError("Correo vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("profiles")
            .addPathSegment("by-email")
            .build()

        val payload = JSONObject()
            .put("email", trimmed)
            .put("actor_email", actorEmail.trim().ifBlank { trimmed })
            .put("username", username)
            .put("bio", bio)
            .put("phone", phone)
            .apply {
                if (avatarUrl != null) {
                    put("avatar_url", avatarUrl)
                }
                if (coverUrl != null) {
                    put("cover_url", coverUrl)
                }
            }

        requestJson(url.toString(), "PUT", payload, onSuccess = { root ->
            val data = root.optJSONObject("data")
            if (data == null) {
                onError("No se pudo actualizar el perfil")
                return@requestJson
            }

            onSuccess(parseProfile(data))
        }, onError = onError)
    }

    fun createPin(
        userEmail: String,
        title: String,
        description: String,
        category: String,
        imageUrls: List<String>,
        allowComments: Boolean = true,
        onSuccess: (Pin) -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        val sanitizedUrls = imageUrls.map { it.trim() }.filter { it.isNotEmpty() }
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }
        if (sanitizedUrls.isEmpty()) {
            onError("No hay imágenes para publicar")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .build()

        val payload = JSONObject()
            .put("user_email", email)
            .put("title", title)
            .put("description", description)
            .put("category", category)
            .put("image_url", sanitizedUrls.first())
            .put("image_urls", JSONArray(sanitizedUrls))
            .put("allow_comments", allowComments)

        requestJson(url.toString(), "POST", payload, onSuccess = { root ->
            val data = root.optJSONObject("data")
            if (data == null) {
                onError("No se pudo crear la publicación")
                return@requestJson
            }
            onSuccess(parsePin(data))
        }, onError = onError)
    }

    fun uploadPinImage(
        userEmail: String,
        imageBytes: ByteArray,
        fileName: String = "image.jpg",
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }
        if (imageBytes.isEmpty()) {
            onError("Imagen vacía")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment("upload")
            .build()

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("user_email", email)
            .addFormDataPart(
                "image",
                fileName.ifBlank { "image.jpg" },
                imageBytes.toRequestBody("image/jpeg".toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                val message = e.message ?: "No se pudo conectar con el backend"
                Handler(Looper.getMainLooper()).post { onError(message) }
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = if (rawBody.isNotBlank()) rawBody else "Error ${response.code}"
                    Handler(Looper.getMainLooper()).post { onError(message) }
                    response.close()
                    return
                }

                try {
                    val root = if (rawBody.isBlank()) JSONObject() else JSONObject(rawBody)
                    val data = root.optJSONObject("data")
                    val imageUrl = data?.optString("image_url", "").orEmpty()
                    if (imageUrl.isBlank()) {
                        Handler(Looper.getMainLooper()).post {
                            onError("El backend no devolvió image_url")
                        }
                    } else {
                        Handler(Looper.getMainLooper()).post { onSuccess(imageUrl) }
                    }
                } catch (_: Exception) {
                    Handler(Looper.getMainLooper()).post { onError("Respuesta inválida del backend") }
                } finally {
                    response.close()
                }
            }
        })
    }

    fun fetchPinComments(
        pinId: String,
        userEmail: String = "",
        onSuccess: (List<MobileComment>) -> Unit,
        onError: (String) -> Unit
    ) {
        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment(pinId)
            .addPathSegment("comments")
            .apply {
                if (userEmail.isNotBlank()) {
                    addQueryParameter("user_email", userEmail.trim())
                }
            }
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess = { root ->
            val data = root.optJSONArray("data") ?: JSONArray()
            onSuccess(parseComments(data))
        }, onError = onError))
    }

    fun createPinComment(
        pinId: String,
        userEmail: String,
        content: String,
        parentId: String? = null,
        onSuccess: (MobileComment) -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        val trimmedContent = content.trim()
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }
        if (trimmedContent.isEmpty()) {
            onError("Comentario vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment(pinId)
            .addPathSegment("comments")
            .build()

        val payload = JSONObject()
            .put("user_email", email)
            .put("content", trimmedContent)
            .apply {
                if (!parentId.isNullOrBlank()) {
                    put("parent_id", parentId.trim())
                }
            }

        requestJson(url.toString(), "POST", payload, onSuccess = { root ->
            val data = root.optJSONObject("data")
            if (data == null) {
                onError("No se pudo publicar el comentario")
            } else {
                onSuccess(parseComment(data))
            }
        }, onError = onError)
    }

    fun deletePinComment(
        pinId: String,
        commentId: String,
        userEmail: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment(pinId)
            .addPathSegment("comments")
            .addPathSegment(commentId)
            .build()

        val payload = JSONObject()
            .put("user_email", email)

        requestJson(url.toString(), "DELETE", payload, onSuccess = {
            onSuccess()
        }, onError = onError)
    }

    fun fetchPinInteractions(
        pinId: String,
        userEmail: String,
        onSuccess: (MobilePinInteractions) -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment(pinId)
            .addPathSegment("interactions")
            .addQueryParameter("user_email", email)
            .build()

        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess = { root ->
            val data = root.optJSONObject("data")
            if (data == null) {
                onError("No se pudo cargar interacciones")
            } else {
                onSuccess(parseInteractions(data))
            }
        }, onError = onError))
    }

    fun setLike(
        pinId: String,
        userEmail: String,
        liked: Boolean,
        onSuccess: (MobilePinInteractions) -> Unit,
        onError: (String) -> Unit
    ) {
        setInteraction(
            pinId = pinId,
            userEmail = userEmail,
            endpoint = "like",
            flagName = "liked",
            value = liked,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun setSaved(
        pinId: String,
        userEmail: String,
        saved: Boolean,
        onSuccess: (MobilePinInteractions) -> Unit,
        onError: (String) -> Unit
    ) {
        setInteraction(
            pinId = pinId,
            userEmail = userEmail,
            endpoint = "save",
            flagName = "saved",
            value = saved,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun deletePin(
        pinId: String,
        userEmail: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment(pinId)
            .build()

        val payload = JSONObject()
            .put("user_email", email)

        requestJson(url.toString(), "DELETE", payload, onSuccess = {
            onSuccess()
        }, onError = onError)
    }

    private fun setInteraction(
        pinId: String,
        userEmail: String,
        endpoint: String,
        flagName: String,
        value: Boolean,
        onSuccess: (MobilePinInteractions) -> Unit,
        onError: (String) -> Unit
    ) {
        val email = userEmail.trim()
        if (email.isEmpty()) {
            onError("Correo vacío")
            return
        }

        val baseUrl = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
        if (baseUrl == null) {
            onError("API_BASE_URL inválida")
            return
        }

        val url = baseUrl.newBuilder()
            .addPathSegment("mobile")
            .addPathSegment("pins")
            .addPathSegment(pinId)
            .addPathSegment(endpoint)
            .build()

        val payload = JSONObject()
            .put("user_email", email)
            .put(flagName, value)

        requestJson(url.toString(), "POST", payload, onSuccess = { root ->
            val data = root.optJSONObject("data")
            if (data == null) {
                onError("No se pudo actualizar interacción")
                return@requestJson
            }
            onSuccess(parseInteractions(data))
        }, onError = onError)
    }

    private fun parsePins(array: JSONArray): List<Pin> {
        val items = ArrayList<Pin>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            items.add(parsePin(item))
        }
        return items
    }

    private fun parseComments(array: JSONArray): List<MobileComment> {
        val items = ArrayList<MobileComment>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            items.add(parseComment(item))
        }
        return items
    }

    private fun parseComment(data: JSONObject): MobileComment {
        val replies = parseComments(data.optJSONArray("replies") ?: JSONArray())
        val id = data.optString("id", "")
        val resolvedId = if (id.isNotBlank()) id else data.optLong("id", 0L).takeIf { it > 0L }?.toString().orEmpty()

        return MobileComment(
            id = resolvedId,
            content = data.optString("content", ""),
            userId = data.optString("user_id", ""),
            userName = data.optString("user_name", "Usuario"),
            userInitial = data.optString("user_initial", "U"),
            createdAt = data.optString("created_at", ""),
            canDelete = data.optBoolean("can_delete", false),
            replies = replies
        )
    }

    private fun parseProfile(data: JSONObject): MobileProfile {
        return MobileProfile(
            id = data.optString("id", ""),
            email = data.optString("email", ""),
            username = data.optString("username", ""),
            bio = data.optString("bio", ""),
            phone = data.optString("phone", ""),
            avatarUrl = data.optString("avatar_url", ""),
            coverUrl = data.optString("cover_url", ""),
            pinsCount = data.optLong("pins_count", 0L),
            likesCount = data.optLong("likes_count", 0L),
            savedCount = data.optLong("saved_count", 0L),
            followersCount = data.optLong("followers_count", 0L),
            followingCount = data.optLong("following_count", 0L),
            canEdit = data.optBoolean("can_edit", false)
        )
    }

    private fun parsePin(pinJson: JSONObject): Pin {
        val idFromString = pinJson.optString("id", "")
        val id = if (idFromString.isNotBlank()) {
            idFromString
        } else {
            val numericId = pinJson.optLong("id", 0L)
            if (numericId > 0L) numericId.toString() else ""
        }

        val imageUrl = pinJson.optString("image_url", "")
        val imageUrls = jsonStringList(pinJson.optJSONArray("image_urls")).ifEmpty {
            if (imageUrl.isBlank()) emptyList() else listOf(imageUrl)
        }

        val keywords = jsonStringList(pinJson.optJSONArray("keywords"))
        val likeCount = pinJson.optLong("like_count", pinJson.optLong("likes_count", 0L))
        val timestamp = pinJson.optLong("timestamp", System.currentTimeMillis())

        return Pin(
            id = id,
            imageUrl = imageUrl,
            imageUrls = imageUrls,
            title = pinJson.optString("title", ""),
            description = pinJson.optString("description", ""),
            keywords = keywords,
            likeCount = likeCount,
            saveCount = pinJson.optLong("save_count", 0L),
            category = pinJson.optString("category", ""),
            userId = pinJson.optString("user_id", ""),
            userEmail = pinJson.optString("user_email", ""),
            userName = pinJson.optString("user_name", ""),
            aspectRatio = pinJson.optDouble("aspect_ratio", 1.0).toFloat(),
            timestamp = timestamp,
            dataSource = "laravel"
        )
    }

    private fun parseInteractions(data: JSONObject): MobilePinInteractions {
        return MobilePinInteractions(
            pinId = data.optString("pin_id", ""),
            liked = data.optBoolean("liked", false),
            saved = data.optBoolean("saved", false),
            likeCount = data.optLong("like_count", 0L),
            saveCount = data.optLong("save_count", 0L),
            canDelete = data.optBoolean("can_delete", false)
        )
    }

    private fun requestJson(
        url: String,
        method: String,
        payload: JSONObject,
        onSuccess: (JSONObject) -> Unit,
        onError: (String) -> Unit
    ) {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val body = payload.toString().toRequestBody(mediaType)

        val builder = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .addHeader("Content-Type", "application/json")
        val request = when (method.uppercase()) {
            "POST" -> builder.post(body).build()
            "PUT" -> builder.put(body).build()
            "DELETE" -> builder.delete(body).build()
            else -> builder.post(body).build()
        }

        client.newCall(request).enqueue(SimpleJsonCallback(onSuccess, onError))
    }

    private fun jsonStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val output = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i, "").trim()
            if (value.isNotEmpty()) {
                output.add(value)
            }
        }
        return output
    }

    private class SimpleJsonCallback(
        private val onSuccess: (JSONObject) -> Unit,
        private val onError: (String) -> Unit
    ) : okhttp3.Callback {
        override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
            val message = e.message ?: "No se pudo conectar con el backend"
            Handler(Looper.getMainLooper()).post { onError(message) }
        }

        override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = if (body.isNotBlank()) body else "Error ${response.code}"
                Handler(Looper.getMainLooper()).post { onError(message) }
                response.close()
                return
            }

            try {
                val json = if (body.isBlank()) JSONObject() else JSONObject(body)
                Handler(Looper.getMainLooper()).post { onSuccess(json) }
            } catch (_: Exception) {
                Handler(Looper.getMainLooper()).post { onError("Respuesta inválida del backend") }
            } finally {
                response.close()
            }
        }
    }
}
