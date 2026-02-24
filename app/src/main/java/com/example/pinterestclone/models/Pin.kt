package com.example.pinterestclone.models

data class Pin(
    val id: String = "",
    val imageUrl: String = "",
    val imageUrls: List<String> = emptyList(),
    val title: String = "",
    val description: String = "",
    val keywords: List<String> = emptyList(),
    val likeCount: Long = 0,
    val saveCount: Long = 0,
    val category: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val aspectRatio: Float = 1.0f,
    val timestamp: Long = System.currentTimeMillis(),
    val dataSource: String = "firebase"
)

private val blockedPinTitles = setOf("devil may cry")

fun Pin.isBlockedPublication(): Boolean {
    return blockedPinTitles.contains(title.trim().lowercase())
}
