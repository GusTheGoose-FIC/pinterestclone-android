package com.example.pinterestclone.adapters

import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.example.pinterestclone.DetailActivity
import com.example.pinterestclone.databinding.ItemPinBinding
import com.example.pinterestclone.models.Pin
import com.bumptech.glide.request.RequestOptions
import com.example.pinterestclone.R
import kotlin.math.roundToInt


class PinAdapter(private val pinList: List<Pin>) :
    RecyclerView.Adapter<PinAdapter.PinViewHolder>() {

    class PinViewHolder(val binding: ItemPinBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PinViewHolder {
        val binding = ItemPinBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PinViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PinViewHolder, position: Int) {
        val pin = pinList[position]

        holder.binding.textTitle.text = pin.title
        holder.binding.textTitle.visibility =
            if (pin.title.isBlank()) android.view.View.GONE else android.view.View.VISIBLE

        holder.binding.textCategory.text = pin.category
        holder.binding.textCategory.visibility =
            if (pin.category.isBlank()) android.view.View.GONE else android.view.View.VISIBLE

        val ratio = pin.aspectRatio.takeIf { it > 0f } ?: 1.0f
        val clampedRatio = ratio.coerceIn(0.6f, 1.8f)
        val ratioW = (clampedRatio * 1000f).roundToInt().coerceAtLeast(1)
        val ratioH = 1000
        val imageParams = holder.binding.imagePin.layoutParams as ConstraintLayout.LayoutParams
        imageParams.dimensionRatio = "W,$ratioW:$ratioH"
        holder.binding.imagePin.layoutParams = imageParams

        val requestOptions = RequestOptions()

        val primaryUrl = pin.imageUrls.firstOrNull().takeIf { !it.isNullOrBlank() } ?: pin.imageUrl
        Glide.with(holder.itemView.context)
            .load(primaryUrl)
            .apply(requestOptions)
            .placeholder(R.drawable.pin_placeholder)
            .error(R.drawable.pin_placeholder)
            .thumbnail(0.15f)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .centerCrop()
            .transition(DrawableTransitionOptions.withCrossFade())
            .into(holder.binding.imagePin)

        holder.binding.root.setOnClickListener {
            val context = holder.itemView.context
            val intent = Intent(context, DetailActivity::class.java)

            intent.putExtra("id", pin.id)
            intent.putExtra("imageUrl", primaryUrl)
            if (pin.imageUrls.isNotEmpty()) {
                intent.putStringArrayListExtra("imageUrls", ArrayList(pin.imageUrls))
            }
            intent.putExtra("title", pin.title)
            intent.putExtra("description", pin.description)
            intent.putExtra("category", pin.category)
            intent.putExtra("dataSource", pin.dataSource)
            intent.putExtra("userName", pin.userName)
            intent.putExtra("userId", pin.userId)
            intent.putExtra("userEmail", pin.userEmail)

            context.startActivity(intent)
        }
    }

    override fun getItemCount(): Int = pinList.size
}
