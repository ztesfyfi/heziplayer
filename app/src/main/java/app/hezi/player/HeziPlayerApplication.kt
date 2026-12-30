package app.hezi.player

import android.app.Application
import app.hezi.player.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class HeziPlayerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@HeziPlayerApplication)
            modules(appModule)
        }
    }
}
