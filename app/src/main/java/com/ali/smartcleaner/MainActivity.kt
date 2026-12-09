package com.ali.smartcleaner
import android.Manifest; import android.app.AlertDialog; import android.content.Intent; import android.content.pm.PackageManager; import android.net.Uri; import android.os.Build; import android.os.Bundle; import android.os.Environment; import android.os.StatFs; import android.provider.Settings; import android.view.View; import android.widget.Button; import android.widget.FrameLayout; import android.widget.ProgressBar; import android.widget.TextView; import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity; import androidx.core.app.ActivityCompat; import androidx.core.content.ContextCompat; import androidx.work.ExistingPeriodicWorkPolicy; import androidx.work.PeriodicWorkRequestBuilder; import androidx.work.WorkManager
import java.io.File; import java.util.Locale; import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private val SHOW_ADS = false
    private val LOCK_PRO_FEATURES = false

    private lateinit var tvStatus: TextView; private lateinit var tvStoragePercent: TextView; private lateinit var tvStorageDetails: TextView; private lateinit var progressStorage: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvStatus = findViewById(R.id.tvStatus); tvStoragePercent = findViewById(R.id.tvStoragePercent); tvStorageDetails = findViewById(R.id.tvStorageDetails); progressStorage = findViewById(R.id.progressStorage)
        findViewById<FrameLayout>(R.id.adContainer).visibility = if (SHOW_ADS) View.VISIBLE else View.GONE
        updateStorageInfo()

        findViewById<Button>(R.id.btnPro).setOnClickListener { showProDialog() }
        findViewById<Button>(R.id.btnScanClean).setOnClickListener { if (hasStoragePermission()) scanJunkPreviewTask() else requestStoragePermission() }
        findViewById<Button>(R.id.btnSecurityScan).setOnClickListener { if (hasStoragePermission()) runSecurityScanTask() else requestStoragePermission() }
        findViewById<Button>(R.id.btnLargeFiles).setOnClickListener { if (hasStoragePermission()) scanLargeFilesTask() else requestStoragePermission() }
        findViewById<Button>(R.id.btnDuplicateFiles).setOnClickListener {
            if (LOCK_PRO_FEATURES) showProDialog() else if (hasStoragePermission()) scanDuplicatesTask() else requestStoragePermission()
        }
        findViewById<Button>(R.id.btnAutoClean).setOnClickListener {
            if (LOCK_PRO_FEATURES) { showProDialog(); return@setOnClickListener }
            val req = PeriodicWorkRequestBuilder<CleanWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork("DailyAutoClean", ExistingPeriodicWorkPolicy.KEEP, req)
            Toast.makeText(this, "Daily Auto-Clean enabled!", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() { super.onResume(); updateStorageInfo() }

    private fun showProDialog() {
        AlertDialog.Builder(this).setTitle("Smart Cleaner PRO ?")
            .setMessage("All Pro features are currently 100% FREE under our Launch Offer!\n\nPro Features Include:\n• Daily Auto-Clean Scheduler\n• Smart Duplicate Photo & File Cleaner\n• 100% Ad-Free Experience")
            .setPositiveButton("Got it!", null).show()
    }

    private fun updateStorageInfo() {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.blockCountLong * stat.blockSizeLong; val free = stat.availableBlocksLong * stat.blockSizeLong; val used = total - free
        val div = 1024.0 * 1024.0 * 1024.0
        val pct = ((used.toDouble() / total.toDouble()) * 100).toInt()
        tvStoragePercent.text = "$pct% Used"; progressStorage.progress = pct
        tvStorageDetails.text = String.format(Locale.US, "Used: %.2f GB  |  Free: %.2f GB  |  Total: %.2f GB", used / div, free / div, total / div)
    }

    private fun hasStoragePermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 101)
    }

    private fun scanJunkPreviewTask() {
        tvStatus.text = "Scanning junk files (Preview mode)..."
        Thread {
            val root = Environment.getExternalStorageDirectory()
            val junkFiles = CleanerEngine.findJunkFiles(root)
            runOnUiThread {
                if (junkFiles.isEmpty()) {
                    val folders = CleanerEngine.cleanEmptyFolders(root)
                    tvStatus.text = "No junk files found! Removed $folders empty folders."
                    updateStorageInfo()
                } else {
                    tvStatus.text = "Found ${junkFiles.size} junk files! Review before deleting."
                    showFilesDialog("Review Junk Files Before Delete", junkFiles, cleanEmptyAfter = true)
                }
            }
        }.start()
    }

    private fun runSecurityScanTask() {
        tvStatus.text = "Scanning for unknown APKs and risky files..."
        Thread {
            val riskyFiles = SecurityScanner.findRiskyFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (riskyFiles.isEmpty()) tvStatus.text = "Device Safe! No unknown APK or risky files found."
                else { tvStatus.text = "Alert: Found ${riskyFiles.size} unknown APK / installer files!"; showFilesDialog("Review Risky & APK Files", riskyFiles) }
            }
        }.start()
    }

    private fun scanLargeFilesTask() {
        tvStatus.text = "Searching for files larger than 50 MB..."
        Thread {
            val largeFiles = CleanerEngine.findLargeFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (largeFiles.isEmpty()) tvStatus.text = "No files larger than 50 MB found!"
                else { tvStatus.text = "Found ${largeFiles.size} large files! Review list."; showFilesDialog("Review Large Files (>50 MB)", largeFiles) }
            }
        }.start()
    }

    private fun scanDuplicatesTask() {
        tvStatus.text = "Scanning for duplicate photos and files..."
        Thread {
            val dupFiles = CleanerEngine.findDuplicateFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (dupFiles.isEmpty()) tvStatus.text = "No duplicate files found!"
                else { tvStatus.text = "Found ${dupFiles.size} duplicate copies (Originals safe)!"; showFilesDialog("Review Duplicate Copies", dupFiles) }
            }
        }.start()
    }

    private fun showFilesDialog(title: String, files: List<File>, cleanEmptyAfter: Boolean = false) {
        val rootPath = Environment.getExternalStorageDirectory().absolutePath
        val items = files.map { file ->
            val shortPath = file.parent?.replace(rootPath, "")?.ifEmpty { "/Root" } ?: ""
            val sizeText = if (file.length() >= 1024 * 1024) String.format(Locale.US, "%.2f MB", file.length() / (1024.0 * 1024.0))
                           else String.format(Locale.US, "%.1f KB", file.length() / 1024.0)
            "${file.name} ($sizeText)\nFolder: $shortPath"
        }.toTypedArray()

        val selected = BooleanArray(files.size) { true }
        AlertDialog.Builder(this).setTitle(title)
            .setMultiChoiceItems(items, selected) { _, which, isChecked -> selected[which] = isChecked }
            .setPositiveButton("Delete Selected") { _, _ ->
                var count = 0; var freed = 0L
                for (i in files.indices) if (selected[i]) { val s = files[i].length(); if (files[i].delete()) { count++; freed += s } }
                val folders = if (cleanEmptyAfter) CleanerEngine.cleanEmptyFolders(Environment.getExternalStorageDirectory()) else 0
                val freedStr = if (freed >= 1024 * 1024) String.format(Locale.US, "%.2f MB", freed / (1024.0 * 1024.0)) else "${freed / 1024} KB"
                tvStatus.text = "Deleted $count Files & $folders Empty Folders ($freedStr Freed)"
                updateStorageInfo()
            }.setNegativeButton("Cancel", null).show()
    }
}
