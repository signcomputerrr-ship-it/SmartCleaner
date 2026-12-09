package com.ali.smartcleaner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvStoragePercent: TextView
    private lateinit var tvStorageDetails: TextView
    private lateinit var progressStorage: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvStoragePercent = findViewById(R.id.tvStoragePercent)
        tvStorageDetails = findViewById(R.id.tvStorageDetails)
        progressStorage = findViewById(R.id.progressStorage)

        updateStorageInfo()

        findViewById<Button>(R.id.btnScanClean).setOnClickListener {
            if (hasStoragePermission()) runCleanTask() else requestStoragePermission()
        }

        findViewById<Button>(R.id.btnAutoClean).setOnClickListener {
            val req = PeriodicWorkRequestBuilder<CleanWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "DailyAutoClean", ExistingPeriodicWorkPolicy.KEEP, req
            )
            Toast.makeText(this, "Daily Auto-Clean ON ho gaya hai!", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        updateStorageInfo()
    }

    private fun updateStorageInfo() {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.blockCountLong * stat.blockSizeLong
        val freeBytes = stat.availableBlocksLong * stat.blockSizeLong
        val usedBytes = totalBytes - freeBytes

        val totalGB = totalBytes / (1024.0 * 1024.0 * 1024.0)
        val usedGB = usedBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGB = freeBytes / (1024.0 * 1024.0 * 1024.0)
        val percent = ((usedBytes.toDouble() / totalBytes.toDouble()) * 100).toInt()

        tvStoragePercent.text = "$percent% Used"
        progressStorage.progress = percent
        tvStorageDetails.text = String.format(
            Locale.US,
            "Used: %.2f GB  |  Free: %.2f GB  |  Total: %.2f GB",
            usedGB, freeGB, totalGB
        )
    }

    private fun hasStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 101)
        }
    }

    private fun runCleanTask() {
        tvStatus.text = "Scanning aur safai ho rahi hai..."
        Thread {
            val res = CleanerEngine.cleanDirectory(Environment.getExternalStorageDirectory())
            runOnUiThread {
                tvStatus.text = "Safai Mukammal!\nDeleted Files: ${res.filesDeleted} | Empty Folders: ${res.foldersDeleted}\nSpace Freed: ${res.bytesFreed / 1024} KB"
                updateStorageInfo()
            }
        }.start()
    }
}
