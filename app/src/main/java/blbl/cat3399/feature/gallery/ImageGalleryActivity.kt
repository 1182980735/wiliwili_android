package blbl.cat3399.feature.gallery

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.BaseActivity
import blbl.cat3399.core.ui.Immersive
import blbl.cat3399.databinding.ActivityImageGalleryBinding

/**
 * 通用图片浏览页
 *
 * 承接动态多图、专栏配图等场景：左右切换、双指缩放、缩放下不误切图。
 * 缩放与手势复用评论区的 [blbl.cat3399.feature.video.comment.VideoCommentImageView]。
 */
class ImageGalleryActivity : BaseActivity() {
    private lateinit var binding: ActivityImageGalleryBinding
    private var urls: List<String> = emptyList()
    private var index: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityImageGalleryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Immersive.apply(this, BiliClient.prefs.fullscreenEnabled)

        urls = intent.getStringArrayListExtra(EXTRA_URLS).orEmpty().filter { it.isNotBlank() }
        index = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (urls.size - 1).coerceAtLeast(0))
        if (urls.isEmpty()) {
            finish()
            return
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.btnPrevious.setOnClickListener { step(-1) }
        binding.btnNext.setOnClickListener { step(1) }
        binding.galleryImage.onNavigatePrevious = { step(-1) }
        binding.galleryImage.onNavigateNext = { step(1) }
        binding.galleryImage.onZoomStateChanged = { updateNavVisibility() }

        showCurrent()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_ESCAPE,
                KeyEvent.KEYCODE_BUTTON_B,
                -> {
                    finish()
                    return true
                }

                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_BUTTON_L1,
                -> {
                    step(-1)
                    return true
                }

                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_BUTTON_R1,
                -> {
                    step(1)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun step(delta: Int) {
        if (urls.size <= 1) return
        if (binding.galleryImage.isZoomed()) return
        val next = (index + delta).coerceIn(0, urls.size - 1)
        if (next == index) return
        index = next
        showCurrent()
    }

    private fun showCurrent() {
        binding.galleryImage.setSourceDimensions(width = null, height = null)
        binding.galleryImage.resetViewport()
        ImageLoader.loadInto(binding.galleryImage, ImageUrl.original(urls.getOrNull(index)))
        binding.tvCounter.text = "${index + 1} / ${urls.size}"
        binding.tvCounter.visibility = if (urls.size > 1) View.VISIBLE else View.GONE
        updateNavVisibility()
    }

    private fun updateNavVisibility() {
        val multi = urls.size > 1 && !binding.galleryImage.isZoomed()
        binding.btnPrevious.visibility = if (multi && index > 0) View.VISIBLE else View.INVISIBLE
        binding.btnNext.visibility = if (multi && index < urls.size - 1) View.VISIBLE else View.INVISIBLE
    }

    companion object {
        private const val EXTRA_URLS = "extra_urls"
        private const val EXTRA_INDEX = "extra_index"

        fun intent(
            context: Context,
            urls: List<String>,
            index: Int = 0,
        ): Intent =
            Intent(context, ImageGalleryActivity::class.java)
                .putStringArrayListExtra(EXTRA_URLS, ArrayList(urls))
                .putExtra(EXTRA_INDEX, index)
    }
}
