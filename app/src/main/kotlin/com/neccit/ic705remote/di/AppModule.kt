package com.neccit.ic705remote.di

import android.content.Context
import com.neccit.ic705remote.audio.AudioCapture
import com.neccit.ic705remote.audio.AudioPlayback
import com.neccit.ic705remote.audio.BluetoothAudioRouter
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.data.db.AppDatabase
import com.neccit.ic705remote.data.db.dao.MemoryChannelDao
import com.neccit.ic705remote.data.db.dao.ProfileDao
import com.neccit.ic705remote.data.db.dao.QsoLogDao
import com.neccit.ic705remote.network.Ic705Session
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
    fun provideProfileDao(db: AppDatabase): ProfileDao = db.profileDao()

    @Provides @Singleton
    fun provideMemoryChannelDao(db: AppDatabase): MemoryChannelDao = db.memoryChannelDao()

    @Provides @Singleton
    fun provideQsoLogDao(db: AppDatabase): QsoLogDao = db.qsoLogDao()

    @Provides @Singleton
    fun provideSession(): Ic705Session = Ic705Session()

    @Provides @Singleton
    fun provideCivController(): CivController = CivController()

    @Provides @Singleton
    fun provideAudioCapture(): AudioCapture = AudioCapture()

    @Provides @Singleton
    fun provideAudioPlayback(): AudioPlayback = AudioPlayback()

    @Provides @Singleton
    fun provideBluetoothRouter(@ApplicationContext ctx: Context): BluetoothAudioRouter =
        BluetoothAudioRouter(ctx)
}
