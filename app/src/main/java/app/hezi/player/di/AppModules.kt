package app.hezi.player.di

import androidx.room.Room
import app.hezi.player.data.error.DefaultAppErrorReporter
import app.hezi.player.data.local.HeziDatabase
import app.hezi.player.data.local.RoomLocalMediaStore
import app.hezi.player.data.preferences.DataStorePlayerPreferencesRepository
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val appModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            HeziDatabase::class.java,
            "hezi-player.db"
        ).build()
    }
    single<LocalMediaStore> { RoomLocalMediaStore(get()) }
    single<PlayerPreferencesRepository> {
        DataStorePlayerPreferencesRepository(androidContext())
    }
    single<AppErrorReporter> { DefaultAppErrorReporter() }
}
