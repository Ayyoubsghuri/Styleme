package app.styleme.closet.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import java.nio.ByteOrder

/**
 * On-device person + clothes segmentation (MediaPipe multiclass selfie model,
 * bundled in assets — nothing leaves the phone).
 * Classes: 0 background, 1 hair, 2 body skin, 3 face skin, 4 clothes, 5 accessories.
 */
object Segmenter {
    class Result(val person: Bitmap, val clothes: Bitmap)

    private var segmenter: ImageSegmenter? = null

    @Synchronized
    private fun get(context: Context): ImageSegmenter? {
        segmenter?.let { return it }
        return try {
            ImageSegmenter.createFromOptions(
                context,
                ImageSegmenter.ImageSegmenterOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/selfie_multiclass_256x256.tflite").setDelegate(Delegate.CPU).build())
                    .setRunningMode(RunningMode.IMAGE)
                    .setOutputCategoryMask(false)
                    .setOutputConfidenceMasks(true)
                    .build(),
            ).also { segmenter = it }
        } catch (t: Throwable) {
            Log.w("StyleMe", "segmenter unavailable", t)
            null
        }
    }

    /** Returns soft alpha masks for the person and their clothes, or null if the model can't run. */
    @Synchronized
    fun segment(context: Context, img: Bitmap): Result? {
        val seg = get(context) ?: return null
        return try {
            val res = seg.segment(BitmapImageBuilder(img).build())
            val masks = res.confidenceMasks().orElse(null) ?: return null
            if (masks.size < 5) return null
            val w = masks[0].width; val h = masks[0].height
            fun floats(i: Int): FloatArray {
                val buf = ByteBufferExtractor.extract(masks[i]).order(ByteOrder.nativeOrder()).asFloatBuffer()
                return FloatArray(buf.remaining()).also { buf.get(it) }
            }
            val bg = floats(0)
            val clothes = floats(4)
            Result(
                person = toAlpha(FloatArray(bg.size) { 1f - bg[it] }, w, h),
                clothes = toAlpha(clothes, w, h),
            ).also { masks.forEach { m -> m.close() } }
        } catch (t: Throwable) {
            Log.w("StyleMe", "segmentation failed", t)
            null
        }
    }

    /** Sharpen the soft model output a little (0.35..0.65 → 0..1) into an alpha mask. */
    private fun toAlpha(p: FloatArray, w: Int, h: Int): Bitmap {
        val px = IntArray(w * h) {
            val v = ((p[it] - 0.35f) / 0.3f).coerceIn(0f, 1f)
            Color.argb((v * 255).toInt(), 0, 0, 0)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
