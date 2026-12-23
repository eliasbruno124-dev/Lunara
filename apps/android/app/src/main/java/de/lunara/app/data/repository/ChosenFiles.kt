package de.lunara.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Files that another app keeps for Lunara, such as the file manager or a cloud service. */
@Singleton
class ChosenFiles @Inject constructor(@ApplicationContext private val context: Context) {
    /**
     * Android creates a new file before anything is written. If it stayed empty, it would pass for a backup.
     * Somebody may also have chosen a file that existed before, so nothing goes that has content.
     */
    suspend fun deleteIfEmpty(file: Uri) {
        withContext(Dispatchers.IO) {
            // Not every place lets somebody else delete.
            runCatching {
                val files = context.contentResolver
                val empty = files.openInputStream(file)?.use { it.read() == -1 } == true
                if (empty) DocumentsContract.deleteDocument(files, file)
            }
        }
    }
}
