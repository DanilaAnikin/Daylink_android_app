package com.daylink.app.util

import android.content.Context
import java.io.File

object AssetExtractor {
    @Synchronized
    fun extractIfNeeded(context: Context, assetName: String): String {
        val outFile = File(context.filesDir, assetName)
        outFile.parentFile?.mkdirs() // ensure e.g. filesDir/snowboy exists
        if (!outFile.exists()) {
            context.assets.open(assetName).use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return outFile.absolutePath
    }
}
