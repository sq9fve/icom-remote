package com.neccit.ic705remote.di

import android.content.Context
import androidx.core.content.edit
import com.neccit.ic705remote.data.db.AppDatabase
import com.neccit.ic705remote.data.db.dao.MemoryChannelDao
import com.neccit.ic705remote.data.db.dao.ProfileDao
import com.neccit.ic705remote.data.db.dao.QsoLogDao
import com.neccit.ic705remote.network.SessionStore
import com.neccit.ic705remote.recording.MediaRecordingFiles
import com.neccit.ic705remote.recording.RecordingFiles
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): AppDatabase = AppDatabase.create(ctx)

    @Provides @Singleton
    fun provideSessionStore(@ApplicationContext ctx: Context): SessionStore = object : SessionStore {
        private val prefs = ctx.getSharedPreferences("open_session", Context.MODE_PRIVATE)
        override fun load(): String? = prefs.getString("trace", null)

        // commit, not apply: the point is to survive being killed at any moment
        override fun save(session: String) {
            prefs.edit(commit = true) { putString("trace", session) }
        }
    }

    @Provides
    fun provideRecordingFiles(files: MediaRecordingFiles): RecordingFiles = files

    @Provides
    fun provideProfileDao(db: AppDatabase): ProfileDao = db.profileDao()

    @Provides
    fun provideMemoryChannelDao(db: AppDatabase): MemoryChannelDao = db.memoryChannelDao()

    @Provides
    fun provideQsoLogDao(db: AppDatabase): QsoLogDao = db.qsoLogDao()
}
