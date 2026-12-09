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
        findViewById<Button>(R.id.btnScanClean).setOnClickListener { if (hasStoragePermission()) runCleanTask() else requestStoragePermission() }
        findViewById<Button>(R.id.btnSecurityScan).setOnClickListener { if (hasStoragePermission()) runSecurityScanTask() else requestStoragePermission() }
        findViewById<Button>(R.id.btnLargeFiles).setOnClickListener { if (hasStoragePermission()) scanLargeFilesTask() else requestStoragePermission() }
        findViewById<Button>(R.id.btnDuplicateFiles).setOnClickListener {
            if (LOCK_PRO_FEATURES) showProDialog() else if (hasStoragePermission()) scanDuplicatesTask() else requestStoragePermission()
        }
        findViewById<Button>(R.id.btnAutoClean).setOnClickListener {
            if (LOCK_PRO_FEATURES) { showProDialog(); return@setOnClickListener }
            val req = PeriodicWorkRequestBuilder<CleanWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork("DailyAutoClean", ExistingPeriodicWorkPolicy.KEEP, req)
            Toast.makeText(this, "Daily Auto-Clean ON ho gaya hai!", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() { super.onResume(); updateStorageInfo() }

    private fun showProDialog() {
        AlertDialog.Builder(this).setTitle("Smart Cleaner PRO ?")
            .setMessage("Abhi launch offer ke tehat tamaam Pro features bilkul MUFT hain!\n\nPro Features:\n• Auto-Clean Scheduler\n• Smart Duplicate Photo & File Cleaner\n• 100% Ad-Free Experience")
            .setPositiveButton("Shukriya!", null).show()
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

    private fun runCleanTask() {
        tvStatus.text = "Scanning aur safai ho rahi hai..."
        Thread {
            val res = CleanerEngine.cleanDirectory(Environment.getExternalStorageDirectory())
            runOnUiThread { tvStatus.text = "Safai Mukammal!\nDeleted Files: ${res.filesDeleted} | Empty Folders: ${res.foldersDeleted}\nSpace Freed: ${res.bytesFreed / 1024} KB"; updateStorageInfo() }
        }.start()
    }

    private fun runSecurityScanTask() {
        tvStatus.text = "Security scan jaari hai (Unknown APKs & Risky Files)..."
        Thread {
            val riskyFiles = SecurityScanner.findRiskyFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (riskyFiles.isEmpty()) tvStatus.text = "Device Safe! Koi bhi unknown APK ya khatarnak file nahi mili."
                else { tvStatus.text = "Alert: ${riskyFiles.size} unknown APK / installer files mil gayin!"; showFilesDialog("Security Scan: Risky & APK Files", riskyFiles) }
            }
        }.start()
    }

    private fun scanLargeFilesTask() {
        tvStatus.text = "50 MB se badi files dhoondi ja rahi hain..."
        Thread {
            val largeFiles = CleanerEngine.findLargeFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (largeFiles.isEmpty()) tvStatus.text = "Koi bhi 50 MB se badi file nahi mili!"
                else { tvStatus.text = "${largeFiles.size} badi files mil gayin!"; showFilesDialog("Large Files (>50 MB)", largeFiles) }
            }
        }.start()
    }

    private fun scanDuplicatesTask() {
        tvStatus.text = "Duplicate photos aur files dhoondi ja rahi hain..."
        Thread {
            val dupFiles = CleanerEngine.findDuplicateFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (dupFiles.isEmpty()) tvStatus.text = "Koi bhi duplicate file nahi mili!"
                else { tvStatus.text = "${dupFiles.size} duplicate copies mil gayin (Original mehfooz hain)!"; showFilesDialog("Duplicate Copies (Original Safe)", dupFiles) }
            }
        }.start()
    }

    private fun showFilesDialog(title: String, files: List<File>) {
        val items = files.map { String.format(Locale.US, "%s (%.2f MB)", it.name, it.length() / (1024.0 * 1024.0)) }.toTypedArray()
        val selected = BooleanArray(files.size) { true }
        AlertDialog.Builder(this).setTitle(title)
            .setMultiChoiceItems(items, selected) { _, which, isChecked -> selected[which] = isChecked }
            .setPositiveButton("Delete Selected") { _, _ ->
                var count = 0; var freed = 0L
                for (i in files.indices) if (selected[i]) { val s = files[i].length(); if (files[i].delete()) { count++; freed += s } }
                tvStatus.text = String.format(Locale.US, "Deleted %d Files (%.2f MB Freed)", count, freed / (1024.0 * 1024.0))
                updateStorageInfo()
            }.setNegativeButton("Cancel", null).show()
    }
}
