package com.islamws.bab

/**
 * What a TikTok post offers him to choose from, and the names the files take.
 *
 * The order here is the order on the sheet, so the best copy the page serves
 * without a watermark is the first row and the one he gets if he just takes the
 * default. A copy that carries a watermark is offered by that name and never
 * first, and a post with nothing to choose between comes back as a single
 * option so no sheet is shown for the sake of it.
 */
object TikTokAsk {

    enum class Kind { VIDEO, AUDIO, PHOTOS }

    class Option(
        val kind: Kind,
        val label: String,
        val detail: String,
        val url: String?,
        val watermark: Boolean = false
    )

    fun options(post: TikTok.Post): List<Option> {
        val out = ArrayList<Option>()
        for (copy in post.copies) {
            out.add(
                Option(
                    kind = Kind.VIDEO,
                    label = copy.label,
                    detail = if (copy.watermark) "Video, with TikTok's watermark" else "Video, no watermark",
                    url = copy.url,
                    watermark = copy.watermark
                )
            )
        }
        // The sound is taken out of the post's own film, so it is offered only
        // when there is a film to take it from, and it is that track itself
        // rather than a second encode of it.
        if (post.copies.isNotEmpty()) {
            out.add(
                Option(
                    kind = Kind.AUDIO,
                    label = "Audio only",
                    detail = "m4a, the post's own sound",
                    url = post.copies.first().url
                )
            )
        }
        if (post.photos.isNotEmpty()) {
            out.add(
                Option(
                    kind = Kind.PHOTOS,
                    label = "Photos (" + post.photos.size + ")",
                    detail = "Pictures, in the post's own order",
                    url = null
                )
            )
        }
        return out
    }

    /** The one choice, when the post offers nothing to choose between. */
    fun only(post: TikTok.Post): Option? = options(post).singleOrNull()

    fun fileName(id: String, option: Option, index: Int = 0): String = when (option.kind) {
        Kind.VIDEO -> "tiktok-" + id + (if (option.watermark) "-watermarked" else "") + ".mp4"
        Kind.AUDIO -> "tiktok-" + id + ".m4a"
        Kind.PHOTOS -> "tiktok-" + id + "-" + (index + 1) + ".jpg"
    }

    fun mime(option: Option): String = when (option.kind) {
        Kind.VIDEO -> "video/mp4"
        Kind.AUDIO -> "audio/mp4"
        Kind.PHOTOS -> "image/jpeg"
    }

    /** What the row says once the choice is made. */
    fun said(option: Option, photos: Int = 0): String = when (option.kind) {
        Kind.VIDEO -> if (option.watermark) {
            "Saving " + option.label + ": TikTok only served this copy with a watermark"
        } else {
            "Saving " + option.label + ", without a watermark"
        }
        Kind.AUDIO -> "Saving the post's own sound as m4a"
        Kind.PHOTOS -> "Saving " + photos + (if (photos == 1) " picture" else " pictures")
    }
}
