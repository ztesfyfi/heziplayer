package app.hezi.player.di

import androidx.room.Room
import app.hezi.player.data.error.DefaultAppErrorReporter
import app.hezi.player.data.network.NetworkClient
import app.hezi.player.data.network.NetworkTextClient
import app.hezi.player.data.local.HeziDatabase
import app.hezi.player.data.local.RoomLocalMediaStore
import app.hezi.player.data.iptv.AndroidKeystoreIptvContentCipher
import app.hezi.player.data.iptv.IptvContentCipher
import app.hezi.player.data.iptv.IptvPlaylistParser
import app.hezi.player.data.iptv.IptvSourceRepository
import app.hezi.player.data.iptv.XmlTvEpgParser
import app.hezi.player.data.preferences.DataStorePlayerPreferencesRepository
import app.hezi.player.data.playback.Media3PlaybackCoordinator
import app.hezi.player.data.tvbox.MediaHubSubscriptionRepository
import app.hezi.player.data.tvbox.TvBoxConfigRepository
import app.hezi.player.data.tvbox.TvBoxJsonConfigParser
import app.hezi.player.data.tvbox.TvBoxMediaRepository
import app.hezi.player.data.tvbox.TvBoxProviderFactory
import app.hezi.player.data.tvbox.TvBoxProviderSource
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import app.hezi.player.domain.playback.PlaybackCoordinator
import app.hezi.player.ui.home.HomeViewModel
import app.hezi.player.ui.home.BrowseViewModel
import app.hezi.player.ui.iptv.IptvViewModel
import app.hezi.player.ui.detail.DetailViewModel
import app.hezi.player.ui.search.SearchViewModel
import app.hezi.player.ui.library.LibraryViewModel
import app.hezi.player.ui.settings.SettingsViewModel
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val appModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            HeziDatabase::class.java,
            "hezi-player.db"
        ).addMigrations(HeziDatabase.MIGRATION_1_2, HeziDatabase.MIGRATION_2_3, HeziDatabase.MIGRATION_3_4, HeziDatabase.MIGRATION_4_5).build()
    }
    single<LocalMediaStore> { RoomLocalMediaStore(get()) }
    single<PlayerPreferencesRepository> {
        DataStorePlayerPreferencesRepository(androidContext())
    }
    single<AppErrorReporter> { DefaultAppErrorReporter() }
    single { NetworkClient() }
    single<NetworkTextClient> { get<NetworkClient>() }
    single { Media3PlaybackCoordinator(androidContext(), get()) }
    single<PlaybackCoordinator> { get<Media3PlaybackCoordinator>() }
    single { TvBoxJsonConfigParser() }
    single<IptvContentCipher> { AndroidKeystoreIptvContentCipher() }
    single { IptvPlaylistParser() }
    single { XmlTvEpgParser() }
    single { IptvSourceRepository(get(), get(), get(), get(), get()) }
    single { TvBoxConfigRepository(get(), get(), get()) }
    single { MediaHubSubscriptionRepository(get(), get(), get()) }
    single { TvBoxProviderFactory(get(), get()) }
    single<TvBoxProviderSource> { get<TvBoxProviderFactory>() }
    single<MediaRepository> { TvBoxMediaRepository(get(), get()) }
    viewModel { HomeViewModel(get(), get(), get()) }
    viewModel { BrowseViewModel(get(), get()) }
    viewModel { IptvViewModel(get(), get()) }
    viewModel { DetailViewModel(get(), get(), get()) }
    viewModel { SearchViewModel(get(), get()) }
    viewModel { LibraryViewModel(get(), get()) }
    viewModel { SettingsViewModel(get(), get()) }
}
