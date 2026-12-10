package com.ali.smartcleaner
import android.Manifest; import android.app.AlertDialog; import android.content.Intent; import android.content.pm.PackageManager; import android.graphics.Color; import android.net.Uri; import android.os.Build; import android.os.Bundle; import android.os.Environment; import android.os.StatFs; import android.provider.Settings; import android.view.Gravity; import android.view.View; import android.view.ViewGroup; import android.webkit.MimeTypeMap; import android.widget.ArrayAdapter; import android.widget.Button; import android.widget.CheckBox; import android.widget.FrameLayout; import android.widget.LinearLayout; import android.widget.ListView; import android.widget.ProgressBar; import android.widget.TextView; import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity; import androidx.core.app.ActivityCompat; import androidx.core.content.ContextCompat; import androidx.core.content.FileProvider; import androidx.work.ExistingPeriodicWorkPolicy; import androidx.work.PeriodicWorkRequestBuilder; import androidx.work.WorkManager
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
        findViewById<Button>(R.id.btnDuplicateFiles).setOnClickListener { if (LOCK_PRO_FEATURES) showProDialog() else if (hasStoragePermission()) scanDuplicatesTask() else requestStoragePermission() }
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
        val div = 1024.0 * 1024.0 * 1024.0; val pct = ((used.toDouble() / total.toDouble()) * 100).toInt()
        tvStoragePercent.text = "$pct% Used"; progressStorage.progress = pct
        tvStorageDetails.text = String.format(Locale.US, "Used: %.2f GB  |  Free: %.2f GB  |  Total: %.2f GB", used / div, free / div, total / div)
    }
    private fun hasStoragePermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 101)
    }

    private fun scanJunkPreviewTask() {
        tvStatus.text = "Scanning junk files..."
        Thread {
            val root = Environment.getExternalStorageDirectory(); val junkFiles = CleanerEngine.findJunkFiles(root)
            runOnUiThread {
                if (junkFiles.isEmpty()) { val f = CleanerEngine.cleanEmptyFolders(root); tvStatus.text = "No junk files found! Removed $f empty folders."; updateStorageInfo() }
                else { tvStatus.text = "Found ${junkFiles.size} junk files! Select items to delete."; showFilesDialog("Review Junk Files", junkFiles, true) }
            }
        }.start()
    }

    private fun runSecurityScanTask() {
        tvStatus.text = "Scanning for unknown APKs and risky files..."
        Thread {
            val risky = SecurityScanner.findRiskyFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (risky.isEmpty()) tvStatus.text = "Device Safe! No unknown APK or risky files found."
                else { tvStatus.text = "Alert: Found ${risky.size} unknown APK files!"; showFilesDialog("Review Risky & APK Files", risky) }
            }
        }.start()
    }

    private fun scanLargeFilesTask() {
        tvStatus.text = "Searching for files larger than 50 MB..."
        Thread {
            val large = CleanerEngine.findLargeFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (large.isEmpty()) tvStatus.text = "No files larger than 50 MB found!"
                else { tvStatus.text = "Found ${large.size} large files! Select items to delete."; showFilesDialog("Large Files (>50 MB)", large) }
            }
        }.start()
    }

    private fun scanDuplicatesTask() {
        tvStatus.text = "Scanning for duplicate photos and files..."
        Thread {
            val dup = CleanerEngine.findDuplicateFiles(Environment.getExternalStorageDirectory())
            runOnUiThread {
                if (dup.isEmpty()) tvStatus.text = "No duplicate files found!"
                else { tvStatus.text = "Found ${dup.size} duplicate copies (Originals safe)!"; showFilesDialog("Duplicate Copies", dup) }
            }
        }.start()
    }

    private fun previewFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
            startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, mime); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }, "Preview File"))
        } catch (e: Exception) { Toast.makeText(this, "Cannot preview (${file.extension})", Toast.LENGTH_SHORT).show() }
    }

    private fun showFilesDialog(title: String, files: List<File>, cleanEmptyAfter: Boolean = false) {
        val rootPath = Environment.getExternalStorageDirectory().absolutePath
        val selected = BooleanArray(files.size) { false }
        val listView = ListView(this).apply { setBackgroundColor(Color.WHITE) }
        listView.adapter = object : ArrayAdapter<File>(this, 0, files) {
            override fun getView(pos: Int, convertView: View?, parent: ViewGroup): View {
                val f = files[pos]
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 18, 20, 18); setBackgroundColor(Color.WHITE) }
                val cb = CheckBox(context).apply { isChecked = selected[pos]; setOnCheckedChangeListener { _, chk -> selected[pos] = chk } }
                val path = f.parent?.replace(rootPath, "")?.ifEmpty { "/Root" } ?: ""
                val sz = if (f.length() >= 1048576) String.format(Locale.US, "%.2f MB", f.length() / 1048576.0) else String.format(Locale.US, "%.1f KB", f.length() / 1024.0)
                val tv = TextView(context).apply { text = "${f.name} ($sz)\nFolder: $path"; textSize = 13f; setTextColor(Color.BLACK); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(10, 0, 10, 0) } }
                val btn = Button(context).apply { text = "View"; textSize = 12f; setBackgroundColor(Color.parseColor("#1976D2")); setTextColor(Color.WHITE); setOnClickListener { previewFile(f) } }
                row.addView(cb); row.addView(tv); row.addView(btn); return row
            }
        }
        AlertDialog.Builder(this).setTitle(title).setView(listView)
            .setPositiveButton("Delete Selected") { _, _ ->
                var cnt = 0; var freed = 0L
                for (i in files.indices) if (selected[i]) { val s = files[i].length(); if (files[i].delete()) { cnt++; freed += s } }
                val fld = if (cleanEmptyAfter) CleanerEngine.cleanEmptyFolders(Environment.getExternalStorageDirectory()) else 0
                val fStr = if (freed >= 1048576) String.format(Locale.US, "%.2f MB", freed / 1048576.0) else "${freed / 1024} KB"
                tvStatus.text = "Deleted $cnt Files & $fld Empty Folders ($fStr Freed)"; updateStorageInfo()
            }.setNegativeButton("Cancel", null).show()
    }
}
