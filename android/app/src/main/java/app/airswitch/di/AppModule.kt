package app.airswitch.di

import android.content.Context
import androidx.room.Room
import app.airswitch.core.ApplicationScope
import app.airswitch.data.DataStoreSettings
import app.airswitch.data.EventLog
import app.airswitch.data.SettingsStore
import app.airswitch.data.room.AirSwitchDatabase
import app.airswitch.data.room.EventDao
import app.airswitch.data.room.RoomEventLog
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideAppScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AirSwitchDatabase =
        Room.databaseBuilder(context, AirSwitchDatabase::class.java, "airswitch.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideEventDao(db: AirSwitchDatabase): EventDao = db.events()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    abstract fun bindSettings(impl: DataStoreSettings): SettingsStore

    @Binds
    abstract fun bindEventLog(impl: RoomEventLog): EventLog
}
