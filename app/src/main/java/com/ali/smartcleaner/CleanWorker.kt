package com.ali.smartcleaner
import android.content.Context; import android.os.Environment; import androidx.work.Worker; import androidx.work.WorkerParameters
class CleanWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result { CleanerEngine.cleanDirectory(Environment.getExternalStorageDirectory()); return Result.success() }
}
