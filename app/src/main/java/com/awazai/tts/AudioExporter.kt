package com.awazai.tts

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object AudioExporter {

    fun saveToDownloads(context: Context, sourceFile: File, prefix: String = "AwazAI"): String {
        val ext = sourceFile.extension.ifBlank { "wav" }
        val mime = if (ext.equals("mp3", true)) "audio/mpeg" else "audio/wav"
        val fileName = "${prefix}_${System.currentTimeMillis()}.$ext"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AwazAI")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Downloads mein file create nahi ho payi.")

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("Output stream open nahi hui.")

            "Downloads/AwazAI/$fileName"
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC),
                "AwazAI"
            ).apply { mkdirs() }
            val dest = File(dir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            dest.absolutePath
        }
    }
}
