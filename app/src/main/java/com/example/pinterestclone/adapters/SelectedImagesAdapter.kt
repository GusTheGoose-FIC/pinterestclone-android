package com.example.pinterestclone.adapters

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.example.pinterestclone.R
import com.example.pinterestclone.databinding.ItemSelectedImageBinding

class SelectedImagesAdapter(
    private val items: MutableList<Uri>,
    private val onRemove: (Int) -> Unit,
    private val onDragStart: (RecyclerView.ViewHolder) -> Unit,
    private val onPreview: (Int) -> Unit
) : RecyclerView.Adapter<SelectedImagesAdapter.ImageViewHolder>() {

    class ImageViewHolder(val binding: ItemSelectedImageBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageViewHolder {
        val binding = ItemSelectedImageBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ImageViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ImageViewHolder, position: Int) {
        val uri = items[position]

        Glide.with(holder.itemView.context)
            .load(uri)
            .placeholder(R.drawable.pin_placeholder)
            .error(R.drawable.pin_placeholder)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .centerCrop()
            .transition(DrawableTransitionOptions.withCrossFade())
            .into(holder.binding.imageThumb)

        holder.binding.textCover.visibility =
            if (position == 0) android.view.View.VISIBLE else android.view.View.GONE

        holder.binding.imageThumb.setOnClickListener {
            val pos = holder.adapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                onPreview(pos)
            }
        }

        holder.binding.btnRemove.setOnClickListener {
            val pos = holder.adapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                onRemove(pos)
            }
        }

        holder.binding.iconDrag.setOnTouchListener { _, _ ->
            onDragStart(holder)
            false
        }
    }

    override fun getItemCount(): Int = items.size
}
