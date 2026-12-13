package dev.keepsake.gallery.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import kotlinx.coroutines.delay
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
    addOnCanceledListener { c.cancel() }
}

/** One lifted person or object, positioned in the source image's pixels. */
class Lifted(val left: Int, val top: Int, val bitmap: Bitmap)

class TextLine(val text: String, val box: Rect)

object Vision {
    private const val TAG = "Keepsake"

    private val segmenter by lazy {
        SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder()
                .enableMultipleSubjects(SubjectSegmenterOptions.SubjectResultOptions.Builder().enableSubjectBitmap().build())
                .build()
        )
    }
    // The Devanagari model reads Latin script as well.
    private val text by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }
    private val faces by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setMinFaceSize(0.08f).build()
        )
    }

    /**
     * The cutout model lives in Google Play services. Apps installed outside the Play Store have to
     * ask for it. Returns null once it is ready, or the reason it is not.
     */
    suspend fun prepareCutout(context: Context): String? = try {
        val client = ModuleInstall.getClient(context)
        suspend fun ready() = client.areModulesAvailable(segmenter).await().areModulesAvailable()
        var ok = ready()
        if (!ok) {
            Log.i(TAG, "Requesting the cutout model")
            client.installModules(ModuleInstallRequest.newBuilder().addApi(segmenter).build()).await()
            var waited = 0
            while (!ok && waited++ < 90) { delay(1000); ok = ready() }
        }
        Log.i(TAG, "Cutout model ready: $ok")
        if (ok) null else "Still downloading the cutout model. Check your internet and try again."
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Cutout model unavailable", e)
        "Couldn't get the cutout model: ${e.message}"
    }

    suspend fun subjects(image: Bitmap): List<Lifted> =
        segmenter.process(InputImage.fromBitmap(image, 0)).await().subjects.mapNotNull { s ->
            s.bitmap?.let { Lifted(s.startX, s.startY, it) }
        }

    suspend fun readText(image: Bitmap): List<TextLine> =
        text.process(InputImage.fromBitmap(image, 0)).await().textBlocks.flatMap { it.lines }
            .mapNotNull { line -> line.boundingBox?.let { TextLine(line.text, it) } }

    suspend fun countFaces(image: Bitmap): Int = faces.process(InputImage.fromBitmap(image, 0)).await().size
}
