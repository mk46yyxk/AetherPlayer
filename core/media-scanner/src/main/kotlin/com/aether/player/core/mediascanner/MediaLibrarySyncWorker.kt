package com.aether.player.core.mediascanner

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ScannerWorkerEntryPoint {
    fun mediaLibraryScanner(): MediaLibraryScanner
}

class MediaLibrarySyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = runCatching {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            ScannerWorkerEntryPoint::class.java,
        )
        entryPoint.mediaLibraryScanner().scanAll()
        Result.success()
    }.getOrElse {
        Result.retry()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "aether_media_library_sync"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<MediaLibrarySyncWorker>().build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
