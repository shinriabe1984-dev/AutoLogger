package com.brainscratch.audiologger

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.brainscratch.audiologger.data.LoggerPrefs
import com.brainscratch.audiologger.service.RecordingService
import com.brainscratch.audiologger.upload.UploadDestination

class MainActivity : AppCompatActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = LoggerPrefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }

        val pathView = TextView(this).apply {
            text = "保存先: ${prefs.getOutputDir(this@MainActivity).absolutePath}"
        }

        val cycleInput = EditText(this).apply {
            hint = "分割分数 (例: 60)"
            setText(prefs.cycleMinutes.toString())
        }

        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                UploadDestination.entries.map { it.name }
            )
            setSelection(UploadDestination.entries.indexOf(prefs.uploadDestination))
        }

        val saveBtn = Button(this).apply {
            text = "設定を保存"
            setOnClickListener {
                prefs.cycleMinutes = cycleInput.text.toString().toIntOrNull() ?: 60
                prefs.uploadDestination = UploadDestination.entries[spinner.selectedItemPosition]
                Toast.makeText(this@MainActivity, "保存しました", Toast.LENGTH_SHORT).show()
            }
        }

        val startBtn = Button(this).apply {
            text = "録音開始"
            setOnClickListener { RecordingService.start(this@MainActivity) }
        }

        val stopBtn = Button(this).apply {
            text = "録音停止"
            setOnClickListener { RecordingService.stop(this@MainActivity) }
        }

        listOf(pathView, cycleInput, spinner, saveBtn, startBtn, stopBtn).forEach { root.addView(it) }
        setContentView(root)

        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)
    }
}
