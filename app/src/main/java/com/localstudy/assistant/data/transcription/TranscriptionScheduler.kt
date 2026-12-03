package com.localstudy.assistant.data.transcription

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranscriptionScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun enqueue(recordingId: String) {
        val request = OneTimeWorkRequestBuilder<TranscriptionWorker>()
            .setInputData(workDataOf(TranscriptionWorker.KEY_RECORDING_ID to recordingId))
            .addTag(TAG_TRANSCRIPTION)
            .addTag(uniqueName(recordingId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(recordingId),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(recordingId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueName(recordingId))
    }

    private fun uniqueName(recordingId: String): String = "$TAG_TRANSCRIPTION-$recordingId"

    private companion object {
        const val TAG_TRANSCRIPTION = "auto_transcription"
    }
}
