package com.neccit.ic705remote.recording

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

private const val FOLDER = "Icom Remote"

/** A file being recorded. Exactly one of [keep] and [discard] must be called at the end. */
interface RecordingTarget {
    val descriptor: ParcelFileDescriptor

    /** Folder shown to the user. */
    val location: String
    fun keep()
    fun discard()
}

fun interface RecordingFiles {
    fun create(name: String): RecordingTarget
}

/** Shared media storage, so other apps can open the files; needs no permission on Android 10+. */
class MediaRecordingFiles @Inject constructor(@ApplicationContext private val context: Context) : RecordingFiles {

    override fun create(name: String): RecordingTarget =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) createShared(name) else createPrivate(name)

    private fun createShared(name: String): RecordingTarget {
        val folder = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Environment.DIRECTORY_RECORDINGS
        else Environment.DIRECTORY_MUSIC) + "/" + FOLDER
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, folder)
            put(MediaStore.Audio.Media.IS_PENDING, 1) // hidden from other apps until complete
        }
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("Storage is not available")
        val pfd = try {
            resolver.openFileDescriptor(uri, "rw") ?: throw IOException("Storage is not available")
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
        return object : RecordingTarget {
            override val descriptor = pfd
            override val location = folder
            override fun keep() {
                pfd.close()
                resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            }

            override fun discard() {
                pfd.close()
                resolver.delete(uri, null, null)
            }
        }
    }

    /** Android 9: the app's own folder, because the shared one would need a storage permission. */
    private fun createPrivate(name: String): RecordingTarget {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: throw IOException("Storage is not available"), FOLDER)
        dir.mkdirs()
        val base = name.substringBeforeLast('.')
        val file = generateSequence(0) { it + 1 }
            .map { File(dir, if (it == 0) name else "$base ($it).m4a") }.first { !it.exists() }
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE)
        return object : RecordingTarget {
            override val descriptor = pfd
            override val location: String = dir.path
            override fun keep() = pfd.close()
            override fun discard() {
                pfd.close()
                file.delete()
            }
        }
    }
}
