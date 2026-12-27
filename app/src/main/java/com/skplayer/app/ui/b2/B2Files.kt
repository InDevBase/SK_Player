package com.skplayer.app.ui.b2

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.skplayer.app.ui.player4.Player4MediaPolicy

/** A pending action the user may approve in the system scoped-storage dialog. */
data class PendingFileAction(
    val kind: Kind,
    val uri: Uri,
    val newName: String? = null,
) {
    enum class Kind { RENAME, DELETE }
}

sealed interface B2FileResult {
    data object Done : B2FileResult
    data class NeedsConsent(val sender: IntentSender) : B2FileResult
    data class Failed(val message: String) : B2FileResult
}

/**
 * Real MediaStore rename/delete with Android scoped-storage consent.
 *
 * Everything destructive is confirmed in the B2 UI first; this layer only talks to the provider
 * and asks the system for write/delete consent when the app does not own the file. No storage
 * bypass, no legacy requestLegacyExternalStorage flag.
 */
object B2Files {

    fun rename(context: Context, uri: Uri, newName: String): B2FileResult {
        if (!Player4MediaPolicy.canModify(uri.toString())) {
            return B2FileResult.Failed("This video cannot be renamed")
        }
        val name = newName.trim()
        B2LibraryPolicy.renameError(name)?.let { return B2FileResult.Failed(it) }
        return try {
            val rows = context.contentResolver.update(uri, valuesFor(name), null, null)
            if (rows > 0) {
                videoRepositoryRefresh()
                B2FileResult.Done
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                writeConsent(context, uri, "This file could not be renamed")
            } else {
                B2FileResult.Failed("The system did not allow renaming this file")
            }
        } catch (security: SecurityException) {
            consentFrom(security) ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                writeConsent(context, uri, "The system did not allow renaming this file")
            } else {
                B2FileResult.Failed("The system did not allow renaming this file")
            }
        } catch (error: Exception) {
            B2FileResult.Failed("This file could not be renamed")
        }
    }

    fun delete(context: Context, uri: Uri): B2FileResult {
        if (!Player4MediaPolicy.canModify(uri.toString())) {
            return B2FileResult.Failed("This video cannot be deleted")
        }
        return try {
            val rows = context.contentResolver.delete(uri, null, null)
            if (rows > 0) {
                videoRepositoryRefresh()
                B2FileResult.Done
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                deleteConsent(context, uri, "This file could not be deleted")
            } else {
                B2FileResult.Failed("The system did not allow deleting this file")
            }
        } catch (security: SecurityException) {
            consentFrom(security) ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                deleteConsent(context, uri, "The system did not allow deleting this file")
            } else {
                B2FileResult.Failed("The system did not allow deleting this file")
            }
        } catch (error: Exception) {
            B2FileResult.Failed("This file could not be deleted")
        }
    }

    /** Called after the system consent dialog returns RESULT_OK. */
    fun completePending(context: Context, action: PendingFileAction): B2FileResult = when (action.kind) {
        PendingFileAction.Kind.RENAME -> {
            val name = action.newName?.trim().orEmpty()
            try {
                val rows = context.contentResolver.update(action.uri, valuesFor(name), null, null)
                if (rows > 0) {
                    videoRepositoryRefresh()
                    B2FileResult.Done
                } else {
                    B2FileResult.Failed("The file could not be renamed")
                }
            } catch (error: Exception) {
                B2FileResult.Failed("The file could not be renamed")
            }
        }
        PendingFileAction.Kind.DELETE -> {
            try {
                if (!exists(context, action.uri)) {
                    videoRepositoryRefresh()
                    B2FileResult.Done
                } else {
                    val rows = context.contentResolver.delete(action.uri, null, null)
                    if (rows > 0 || !exists(context, action.uri)) {
                        videoRepositoryRefresh()
                        B2FileResult.Done
                    } else {
                        B2FileResult.Failed("The file could not be deleted")
                    }
                }
            } catch (error: Exception) {
                B2FileResult.Failed("The file could not be deleted")
            }
        }
    }

    private fun valuesFor(name: String) = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
    }

    private fun exists(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { c ->
            c.moveToFirst()
        } ?: false
    }.getOrDefault(false)

    private fun consentFrom(security: SecurityException): B2FileResult? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val recoverable = security as? RecoverableSecurityException ?: return null
        val sender = recoverable.userAction?.actionIntent?.intentSender ?: return null
        return B2FileResult.NeedsConsent(sender)
    }

    private fun writeConsent(context: Context, uri: Uri, failure: String): B2FileResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return B2FileResult.Failed(failure)
        val sender = runCatching {
            MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender
        }.getOrNull()
        return if (sender != null) B2FileResult.NeedsConsent(sender) else B2FileResult.Failed(failure)
    }

    private fun deleteConsent(context: Context, uri: Uri, failure: String): B2FileResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return B2FileResult.Failed(failure)
        val sender = runCatching {
            MediaStore.createDeleteRequest(context.contentResolver, listOf(uri)).intentSender
        }.getOrNull()
        return if (sender != null) B2FileResult.NeedsConsent(sender) else B2FileResult.Failed(failure)
    }

    private fun videoRepositoryRefresh() {
        com.skplayer.app.data.VideoRepository.invalidate()
    }
}
