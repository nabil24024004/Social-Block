package com.neosparkx.socialblock.ui.components

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Renders animated .webp resources from res/raw/ using native API 28+ (Android 12+) ImageDecoder + AnimatedImageDrawable.
 */
@Composable
fun AnimatedWebpView(
    @RawRes rawResId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    scaleType: ImageView.ScaleType = ImageView.ScaleType.FIT_CENTER,
    repeatCount: Int = AnimatedImageDrawable.REPEAT_INFINITE
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            ImageView(ctx).apply {
                this.contentDescription = contentDescription
                this.scaleType = scaleType
                this.adjustViewBounds = (scaleType == ImageView.ScaleType.FIT_CENTER)
                tag = rawResId
                runCatching {
                    val source = ImageDecoder.createSource(ctx.resources, rawResId)
                    val drawable = ImageDecoder.decodeDrawable(source)
                    setImageDrawable(drawable)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = repeatCount
                        drawable.start()
                    }
                }
            }
        },
        update = { iv ->
            iv.scaleType = scaleType
            iv.adjustViewBounds = (scaleType == ImageView.ScaleType.FIT_CENTER)
            val currentTag = iv.tag as? Int
            if (currentTag != rawResId) {
                iv.tag = rawResId
                runCatching {
                    val source = ImageDecoder.createSource(iv.context.resources, rawResId)
                    val drawable = ImageDecoder.decodeDrawable(source)
                    iv.setImageDrawable(drawable)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = repeatCount
                        drawable.start()
                    }
                }
            }
        },
        onRelease = { iv ->
            (iv.drawable as? AnimatedImageDrawable)?.stop()
        }
    )
}
