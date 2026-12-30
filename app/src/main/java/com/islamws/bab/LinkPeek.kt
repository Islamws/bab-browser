package com.islamws.bab

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * A look at a link without leaving the page: the link opens in a card that
 * rises from the bottom, with the page he was reading still behind it. From
 * the card it can be opened in a tab, opened privately or shared; dragging the
 * card down, tapping outside it or the back button puts it away.
 *
 * Links followed inside the card stay in the card. The card's page is a page
 * like any other, so the same shield keeps ads out of it.
 */
class LinkPeek(
    private val activity: Activity,
    private val agent: String?,
    private val blocks: (WebResourceRequest, String) -> Boolean,
    private val onOpen: (String) -> Unit,
    private val onPrivate: (String) -> Unit,
    private val onShare: (String) -> Unit
) {

    private val dialog = Dialog(activity)
    private val web = WebView(activity)
    private val title = TextView(activity)
    private val sub = TextView(activity)
    private val loading = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal)
    private val card = LinearLayout(activity)
    @Volatile private var pageHost = ""
    private var current = ""

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
    private fun colour(id: Int): Int = ContextCompat.getColor(activity, id)

    fun show(url: String) {
        current = url
        pageHost = Urls.host(url)
        build()
        web.loadUrl(url)
        dialog.show()
            Lang.watch(dialog.window?.decorView)
    }

    private fun build() {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_panel)
        card.clipToOutline = true
        card.setPadding(0, dp(8), 0, 0)

        val handle = View(activity)
        handle.background = GradientDrawable().apply {
            cornerRadius = dp(3).toFloat()
            setColor(colour(R.color.text_secondary))
        }
        handle.alpha = 0.5f
        val handleParams = LinearLayout.LayoutParams(dp(40), dp(5))
        handleParams.gravity = Gravity.CENTER_HORIZONTAL
        card.addView(handle, handleParams)

        val head = LinearLayout(activity)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(16), dp(8), dp(8), dp(8))

        val words = LinearLayout(activity)
        words.orientation = LinearLayout.VERTICAL
        title.setTextColor(colour(R.color.text_primary))
        title.textSize = 15f
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        title.text = Urls.host(current)
        sub.setTextColor(colour(R.color.text_secondary))
        sub.textSize = 12f
        sub.maxLines = 1
        sub.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        sub.text = Urls.pretty(current)
        words.addView(title)
        words.addView(sub)
        head.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        head.addView(button(R.drawable.ic_open_tab, "Open in a new tab") {
            dialog.dismiss()
            onOpen(current)
        })
        head.addView(button(R.drawable.ic_incognito, "Open in a private tab") {
            dialog.dismiss()
            onPrivate(current)
        })
        head.addView(button(R.drawable.ic_share, "Share") { onShare(current) })
        head.addView(button(R.drawable.ic_close, "Close") { dialog.dismiss() })
        card.addView(head)

        loading.max = 100
        loading.progressTintList = android.content.res.ColorStateList.valueOf(colour(R.color.accent))
        card.addView(loading, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)))

        setUpWeb()
        card.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Dragging the handle or the head moves the card; far enough, it goes.
        val drag = dragToClose()
        handle.setOnTouchListener(drag)
        head.setOnTouchListener(drag)
        words.setOnTouchListener(drag)

        val holder = FrameLayout(activity)
        val height = (activity.resources.displayMetrics.heightPixels * 0.78f).toInt()
        val cardParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)
        cardParams.gravity = Gravity.BOTTOM
        cardParams.setMargins(dp(6), 0, dp(6), dp(6))
        holder.addView(card, cardParams)
        dialog.setContentView(holder)
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.BOTTOM)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(0.35f)
            w.setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener {
            try {
                web.stopLoading()
                (web.parent as? ViewGroup)?.removeView(web)
                web.destroy()
            } catch (e: Throwable) {
                // Already gone.
            }
        }
    }

    private fun button(icon: Int, label: String, onClick: () -> Unit): ImageView {
        val view = ImageView(activity)
        view.setImageResource(icon)
        view.setColorFilter(colour(R.color.text_primary))
        view.contentDescription = label
        view.setPadding(dp(11), dp(11), dp(11), dp(11))
        val ripple = android.util.TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        view.setBackgroundResource(ripple.resourceId)
        view.layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        view.setOnClickListener { onClick() }
        return view
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private fun setUpWeb() {
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        if (!agent.isNullOrEmpty()) s.userAgentString = agent
        web.setBackgroundColor(colour(R.color.panel_fill))
        web.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(
                view: WebView,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean {
                // A preview whose engine died is just a card to close; the
                // page behind it was never touched.
                WebEngine.rendererGone(view, detail)
                dialog.dismiss()
                return true
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                // Only pages stay in the card; anything else is the browser's job.
                if (!url.startsWith("http")) {
                    dialog.dismiss()
                    onOpen(url)
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                if (url != null) {
                    current = url
                    pageHost = Urls.host(url)
                    title.text = pageHost
                    sub.text = Urls.pretty(url)
                }
                loading.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView, url: String?) {
                loading.visibility = View.GONE
                val name = view.title
                if (!name.isNullOrBlank() && name != url) title.text = name
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return try {
                    if (!request.isForMainFrame && blocks(request, pageHost)) {
                        WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                    } else {
                        null
                    }
                } catch (e: Throwable) {
                    null
                }
            }
        }
        web.webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                loading.progress = newProgress
            }
        }
    }

    private fun dragToClose(): View.OnTouchListener = object : View.OnTouchListener {
        private var startY = 0f
        private var moving = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    moving = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val down = (event.rawY - startY).coerceAtLeast(0f)
                    if (down > dp(8)) moving = true
                    if (moving) card.translationY = down
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val down = event.rawY - startY
                    if (moving && PeekDrag.closes(down, card.height.toFloat())) {
                        card.animate().translationY(card.height.toFloat()).setDuration(Motion.ms(160))
                            .withEndAction { dialog.dismiss() }.start()
                    } else {
                        card.animate().translationY(0f).setDuration(Motion.ms(160)).start()
                        if (!moving && event.actionMasked == MotionEvent.ACTION_UP) view.performClick()
                    }
                    return true
                }
            }
            return false
        }
    }
}

/** Whether a drag down puts the card away: a fifth of its height is enough. */
object PeekDrag {
    fun closes(down: Float, height: Float): Boolean = height > 0f && down > height * 0.2f
}
