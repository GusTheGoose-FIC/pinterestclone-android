package com.example.pinterestclone

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import com.example.pinterestclone.adapters.ImagePagerAdapter
import com.example.pinterestclone.databinding.DialogFullscreenImagesBinding

class FullscreenImagesDialogFragment : DialogFragment() {

    private var _binding: DialogFullscreenImagesBinding? = null
    private val binding get() = _binding!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogFullscreenImagesBinding.inflate(inflater, container, false)

        val images = arguments?.getStringArrayList(ARG_IMAGES).orEmpty()
        val startIndex = arguments?.getInt(ARG_INDEX, 0) ?: 0

        binding.pagerFull.adapter = ImagePagerAdapter(images)
        binding.pagerFull.setCurrentItem(startIndex.coerceAtMost(images.size.coerceAtLeast(1) - 1), false)

        fun updateCount(position: Int) {
            val total = images.size
            binding.textCount.text = "${position + 1} / $total"
            binding.textCount.visibility = if (total <= 1) View.GONE else View.VISIBLE
        }

        binding.pagerFull.registerOnPageChangeCallback(
            object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updateCount(position)
                }
            }
        )

        updateCount(binding.pagerFull.currentItem)
        binding.btnClose.setOnClickListener { dismiss() }
        binding.root.setOnClickListener { dismiss() }

        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_IMAGES = "images"
        private const val ARG_INDEX = "index"

        fun newInstance(images: ArrayList<String>, index: Int): FullscreenImagesDialogFragment {
            val frag = FullscreenImagesDialogFragment()
            frag.arguments = Bundle().apply {
                putStringArrayList(ARG_IMAGES, images)
                putInt(ARG_INDEX, index)
            }
            return frag
        }
    }
}
