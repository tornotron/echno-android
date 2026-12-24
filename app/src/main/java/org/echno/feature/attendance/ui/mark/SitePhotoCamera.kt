package org.echno.feature.attendance.ui.mark

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.echno.R
import timber.log.Timber

/**
 * The back camera's live view with a round shutter at the bottom. The gallery is never offered: the photo
 * is taken here and now. On capture the picture is saved upright, scaled down and compressed, and handed
 * to [onCaptured]; [onFailed] when the camera can't start or the capture fails.
 */
@Composable
internal fun SitePhotoCamera(onCaptured: (File) -> Unit, onFailed: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val previewView =
        remember {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }
    val imageCapture =
        remember {
            ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(Size(MAX_SIDE, MAX_SIDE * 3 / 4), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                        )
                        .build()
                )
                .build()
        }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var capturing by remember { mutableStateOf(false) }

    LaunchedEffect(lifecycleOwner) {
        try {
            val cameras = ProcessCameraProvider.awaitInstance(context)
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            cameras.unbindAll()
            cameras.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
            provider = cameras
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Couldn't start the camera")
            onFailed()
        }
    }
    DisposableEffect(provider) {
        val bound = provider
        onDispose { bound?.unbindAll() }
    }

    Box(modifier) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Surface(
            onClick = {
                if (capturing) return@Surface
                capturing = true
                imageCapture.takePicture(
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            // The frame is read and released at once; rotating and compressing happen off the main thread.
                            val frame = image.toBitmap()
                            val rotation = image.imageInfo.rotationDegrees
                            image.close()
                            scope.launch {
                                val file = withContext(Dispatchers.IO) { saveUpright(context, frame, rotation) }
                                capturing = false
                                if (file != null) onCaptured(file) else onFailed()
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            Timber.w(exception, "Couldn't take the site photo")
                            capturing = false
                            onFailed()
                        }
                    }
                )
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(60.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.primary,
            enabled = provider != null && !capturing
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (capturing) {
                    CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp)
                } else {
                    Icon(
                        painterResource(R.drawable.ic_camera),
                        contentDescription = stringResource(R.string.attendance_photo_take),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

/** A photo already taken, filling its frame. */
@Composable
internal fun SitePhotoPreview(photo: File, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, photo) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(photo.path)?.asImageBitmap() }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(
                shown,
                contentDescription = stringResource(R.string.attendance_photo_taken),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            CircularProgressIndicator(Modifier.size(28.dp))
        }
    }
}

/** Turns [frame] upright, fits it within [MAX_SIDE] and writes it as a JPEG in the cache. Null if it can't be written. */
private fun saveUpright(context: Context, frame: Bitmap, rotationDegrees: Int): File? = try {
    val scale = MAX_SIDE.toFloat() / max(frame.width, frame.height)
    val matrix =
        Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
        }
    val upright = Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, matrix, true)
    val directory = File(context.cacheDir, PHOTO_DIRECTORY).apply { mkdirs() }
    val file = File(directory, "site-${UUID.randomUUID()}.jpg")
    FileOutputStream(file).use { upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    if (upright !== frame) upright.recycle()
    frame.recycle()
    file
} catch (e: Exception) {
    Timber.w(e, "Couldn't save the site photo")
    null
}

/** Where taken photos wait until they are sent; Mark Attendance deletes each once it is sent or dropped. */
internal const val PHOTO_DIRECTORY = "attendance-photos"

/** The longest side of a saved photo, in pixels: plenty to see the site, a few hundred kilobytes to send. */
private const val MAX_SIDE = 1600

private const val JPEG_QUALITY = 85
