package com.college.lostandfound

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

object MediaUtils {

    fun createCameraTempUri(context: Context): Uri {
        val tempFile = File.createTempFile("student_photo_", ".jpg", context.cacheDir)
        return androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
    }

    /**
     * Reads an image URI, corrects EXIF orientation, center-crops to a square,
     * and compresses to lightweight 256x256 JPEG Base64 data URI (~15-25 KB).
     */
    fun compressUriToProfilePhotoBase64(context: Context, uri: Uri): String {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) {
            throw IllegalArgumentException("Please select a valid image file.")
        }

        var sampleSize = 1
        while (origW / sampleSize > 1024 || origH / sampleSize > 1024) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalArgumentException("Could not read selected image.")

        val rotationDeg = try {
            context.contentResolver.openInputStream(uri)?.use { exStream ->
                val exif = ExifInterface(exStream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }

        val oriented = if (rotationDeg != 0f) {
            val m = Matrix().apply { postRotate(rotationDeg) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
            if (rotated != decoded) decoded.recycle()
            rotated
        } else decoded

        val side = min(oriented.width, oriented.height)
        val sx = (oriented.width - side) / 2
        val sy = (oriented.height - side) / 2
        val cropped = Bitmap.createBitmap(oriented, sx, sy, side, side)
        if (cropped != oriented) oriented.recycle()

        fun encodeAt(dim: Int, quality: Int): String {
            val outBmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBmp)
            canvas.drawColor(Color.WHITE)
            val scaled = Bitmap.createScaledBitmap(cropped, dim, dim, true)
            canvas.drawBitmap(scaled, 0f, 0f, null)
            if (scaled != cropped) scaled.recycle()

            val baos = ByteArrayOutputStream()
            outBmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            outBmp.recycle()
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            return "data:image/jpeg;base64,$b64"
        }

        val result = encodeAt(256, 78).let { first ->
            if (first.length > 160_000) encodeAt(192, 65) else first
        }
        cropped.recycle()
        return result
    }

    fun decodeDataUriToImageBitmap(dataUri: String?): ImageBitmap? {
        if (dataUri.isNullOrBlank()) return null
        return try {
            val comma = dataUri.indexOf(',')
            val b64 = if (comma >= 0) dataUri.substring(comma + 1) else dataUri
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Saves UTF-8 CSV content cleanly into the Android device's public Downloads folder.
     */
    fun saveCsvToDownloads(context: Context, fileName: String, content: String): String {
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Downloads entry.")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Could not write CSV file.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Saved to Downloads/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { it.write(bytes) }
            return "Saved to Downloads/$fileName"
        }
    }

    /**
     * Opens the device's default SMS/Messages app pre-filled with the recipient phone number
     * and ready-to-send message body (no SEND_SMS runtime permission needed).
     */
    fun openSmsComposer(context: Context, phone: String, message: String): Pair<Boolean, String> {
        val cleaned = phone.trim().filter { it.isDigit() || it == '+' }
        if (cleaned.isBlank()) {
            return Pair(false, "No phone number available for this student.")
        }
        val schemes = listOf("smsto:", "sms:")
        for (scheme in schemes) {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("$scheme${Uri.encode(cleaned)}")).apply {
                putExtra("sms_body", message)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            try {
                context.startActivity(intent)
                return Pair(true, "Opened SMS app")
            } catch (_: ActivityNotFoundException) {
            } catch (e: Exception) {
                return Pair(false, e.message ?: "Could not open SMS app")
            }
        }
        return Pair(false, "No SMS app found on this device.")
    }
}
