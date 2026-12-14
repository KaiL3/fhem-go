package de.kail3.fhem.app.core.data.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.kail3.fhem.app.core.data.database.AppDatabase
import de.kail3.fhem.app.core.data.database.InstanceDao
import de.kail3.fhem.app.core.data.instance.InstanceRepository
import de.kail3.fhem.app.core.data.instance.RoomInstanceRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.FILE_NAME).build()

    @Provides
    fun provideInstanceDao(database: AppDatabase): InstanceDao = database.instanceDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindInstanceRepository(impl: RoomInstanceRepository): InstanceRepository
}
