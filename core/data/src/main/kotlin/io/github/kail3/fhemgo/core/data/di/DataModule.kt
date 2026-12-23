package io.github.kail3.fhemgo.core.data.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import io.github.kail3.fhemgo.core.data.chart.ChartRepository
import io.github.kail3.fhemgo.core.data.chart.SessionChartRepository
import io.github.kail3.fhemgo.core.data.dashboard.DashboardRepository
import io.github.kail3.fhemgo.core.data.dashboard.DatabaseDashboardRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.kail3.fhemgo.core.data.cache.DeviceCache
import io.github.kail3.fhemgo.core.data.cache.RoomDeviceCache
import io.github.kail3.fhemgo.core.data.credential.CredentialStore
import io.github.kail3.fhemgo.core.data.credential.VaultCredentialStore
import io.github.kail3.fhemgo.core.data.database.AppDatabase
import io.github.kail3.fhemgo.core.data.database.CacheDatabase
import io.github.kail3.fhemgo.core.data.database.CredentialDao
import io.github.kail3.fhemgo.core.data.database.DashboardDao
import io.github.kail3.fhemgo.core.data.database.DeviceCacheDao
import io.github.kail3.fhemgo.core.data.database.InstanceDao
import io.github.kail3.fhemgo.core.data.database.RoomColorDao
import io.github.kail3.fhemgo.core.data.database.SecretsDatabase
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.data.device.IconRepository
import io.github.kail3.fhemgo.core.data.device.SessionIconRepository
import io.github.kail3.fhemgo.core.data.device.SessionDeviceRepository
import io.github.kail3.fhemgo.core.data.instance.ActiveInstanceStore
import io.github.kail3.fhemgo.core.data.instance.InstanceRepository
import io.github.kail3.fhemgo.core.data.instance.PreferencesActiveInstanceStore
import io.github.kail3.fhemgo.core.data.instance.DatabaseRoomColorStore
import io.github.kail3.fhemgo.core.data.instance.RoomColorStore
import io.github.kail3.fhemgo.core.data.instance.RoomInstanceRepository
import io.github.kail3.fhemgo.core.data.session.ConnectivityNetworkMonitor
import io.github.kail3.fhemgo.core.data.session.LocalNetworkAccess
import io.github.kail3.fhemgo.core.data.session.PermissionLocalNetworkAccess
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.data.settings.PreferencesAppSettings
import io.github.kail3.fhemgo.core.data.session.NetworkMonitor
import io.github.kail3.fhemgo.core.demo.DemoFhem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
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

    @Provides
    fun provideRoomColorDao(database: AppDatabase): RoomColorDao = database.roomColorDao()

    @Provides
    fun provideDashboardDao(database: AppDatabase): DashboardDao = database.dashboardDao()

    @Provides
    @Singleton
    fun provideSecretsDatabase(@ApplicationContext context: Context): SecretsDatabase =
        Room.databaseBuilder(context, SecretsDatabase::class.java, SecretsDatabase.FILE_NAME).build()

    @Provides
    fun provideCredentialDao(database: SecretsDatabase): CredentialDao = database.credentialDao()

    @Provides
    @Singleton
    fun provideCacheDatabase(@ApplicationContext context: Context): CacheDatabase =
        // The cache can always be rebuilt from FHEM: no migrations, start over instead.
        Room.databaseBuilder(context, CacheDatabase::class.java, CacheDatabase.FILE_NAME)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideDeviceCacheDao(database: CacheDatabase): DeviceCacheDao = database.deviceCacheDao()
}

@Module
@InstallIn(SingletonComponent::class)
object CoroutinesModule {

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * The app-wide client; FHEM clients derive their own from it, so they share
     * connection pool and threads. The demo FHEM (INS-09) answers the requests
     * to its own host before they reach the network; all others pass through.
     */
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder().addInterceptor(DemoFhem()).build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindInstanceRepository(impl: RoomInstanceRepository): InstanceRepository

    @Binds
    abstract fun bindActiveInstanceStore(impl: PreferencesActiveInstanceStore): ActiveInstanceStore

    @Binds
    abstract fun bindRoomColorStore(impl: DatabaseRoomColorStore): RoomColorStore

    @Binds
    abstract fun bindDashboardRepository(impl: DatabaseDashboardRepository): DashboardRepository

    @Binds
    abstract fun bindCredentialStore(impl: VaultCredentialStore): CredentialStore

    @Binds
    abstract fun bindDeviceRepository(impl: SessionDeviceRepository): DeviceRepository

    @Binds
    abstract fun bindChartRepository(impl: SessionChartRepository): ChartRepository

    @Binds
    abstract fun bindIconRepository(impl: SessionIconRepository): IconRepository

    @Binds
    abstract fun bindAppSettings(impl: PreferencesAppSettings): AppSettings

    @Binds
    abstract fun bindDeviceCache(impl: RoomDeviceCache): DeviceCache

    @Binds
    abstract fun bindNetworkMonitor(impl: ConnectivityNetworkMonitor): NetworkMonitor

    @Binds
    abstract fun bindLocalNetworkAccess(impl: PermissionLocalNetworkAccess): LocalNetworkAccess
}
