package com.daylink.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.net.toFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * T088: ImageUploadHelper.kt - Image compression and upload utilities
 *
 * Features:
 * - Compress image to <5MB
 * - Convert URI to File for Retrofit
 * - Show upload progress
 * - Handle gallery/camera images
 */
object ImageUploadHelper {

    private const val MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024  // 5MB
    private const val MAX_IMAGE_DIMENSION = 1920  // Max width/height in pixels
    private const val COMPRESSION_QUALITY = 85  // JPEG quality (0-100)

    /**
     * Compress image from URI to meet size constraints
     * @param context Application context
     * @param uri Image URI from gallery or camera
     * @return Compressed image file, or null if failed
     */
    fun compressImage(context: Context, uri: Uri): File? {
        try {
            // Open input stream from URI
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()

            // Scale down if needed
            val scaledBitmap = scaleDownBitmap(bitmap)

            // Create temporary file
            val tempFile = File.createTempFile("issue_image_", ".jpg", context.cacheDir)

            // Compress to JPEG
            FileOutputStream(tempFile).use { outputStream ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, COMPRESSION_QUALITY, outputStream)
            }

            // Check file size
            if (tempFile.length() > MAX_FILE_SIZE_BYTES) {
                // Try lower quality
                FileOutputStream(tempFile).use { outputStream ->
                    scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
                }
            }

            bitmap.recycle()
            scaledBitmap.recycle()

            return if (tempFile.length() <= MAX_FILE_SIZE_BYTES) tempFile else null
        } catch (e: IOException) {
            e.printStackTrace()
            return null
        }
    }

    /**
     * Scale down bitmap if dimensions exceed max
     * @param bitmap Original bitmap
     * @return Scaled bitmap (may be same as original if already small enough)
     */
    private fun scaleDownBitmap(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height

        // Check if scaling needed
        if (width <= MAX_IMAGE_DIMENSION && height <= MAX_IMAGE_DIMENSION) {
            return bitmap
        }

        // Calculate scale factor
        val scaleFactor = if (width > height) {
            MAX_IMAGE_DIMENSION.toFloat() / width
        } else {
            MAX_IMAGE_DIMENSION.toFloat() / height
        }

        val newWidth = (width * scaleFactor).toInt()
        val newHeight = (height * scaleFactor).toInt()

        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    /**
     * Get file size in human-readable format
     * @param file File to check
     * @return Size string (e.g., "2.3 MB")
     */
    fun getFileSizeString(file: File): String {
        val bytes = file.length()
        val kb = bytes / 1024.0
        val mb = kb / 1024.0

        return when {
            mb >= 1.0 -> "%.2f MB".format(mb)
            kb >= 1.0 -> "%.2f KB".format(kb)
            else -> "$bytes bytes"
        }
    }

    /**
     * Check if file size is within limits
     * @param file File to check
     * @return true if file size <= 5MB
     */
    fun isFileSizeValid(file: File): Boolean {
        return file.length() <= MAX_FILE_SIZE_BYTES
    }

    /**
     * Delete temporary file after upload
     * @param file Temporary file created by compressImage
     */
    fun deleteTempFile(file: File) {
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
