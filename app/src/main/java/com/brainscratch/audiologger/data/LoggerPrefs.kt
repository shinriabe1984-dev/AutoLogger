package com.brainscratch.audiologger.data

import android.content.Context
import com.brainscratch.audiologger.upload.UploadDestination
import java.io.File

class LoggerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("logger_prefs", Context.MODE_PRIVATE)

    var cycleMinutes: Int
        get() = prefs.getInt("cycle_minutes", 60)
        set(value) = prefs.edit().putInt("cycle_minutes", value.coerceAtLeast(1)).apply()

    var uploadDestination: UploadDestination
        get() = runCatching {
            UploadDestination.valueOf(prefs.getString("upload_dest", UploadDestination.NONE.name)!!)
        }.getOrDefault(UploadDestination.NONE)
        set(value) = prefs.edit().putString("upload_dest", value.name).apply()

    fun getOutputDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "AutoLogger").apply { mkdirs() }
    }
}
