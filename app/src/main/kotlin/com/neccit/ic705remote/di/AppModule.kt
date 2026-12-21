package com.neccit.ic705remote.di

import android.content.Context
import com.neccit.ic705remote.data.db.AppDatabase
import com.neccit.ic705remote.data.db.dao.MemoryChannelDao
import com.neccit.ic705remote.data.db.dao.ProfileDao
import com.neccit.ic705remote.data.db.dao.QsoLogDao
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

    @Provides
    fun provideProfileDao(db: AppDatabase): ProfileDao = db.profileDao()

    @Provides
    fun provideMemoryChannelDao(db: AppDatabase): MemoryChannelDao = db.memoryChannelDao()

    @Provides
    fun provideQsoLogDao(db: AppDatabase): QsoLogDao = db.qsoLogDao()
}
