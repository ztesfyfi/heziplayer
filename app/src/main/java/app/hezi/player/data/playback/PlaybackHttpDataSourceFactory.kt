package app.hezi.player.data.playback

import app.hezi.player.domain.model.PlaybackUrl
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * One HTTP data source policy for HLS/DASH manifests, segments, keys and subtitles.
 * A fresh factory is required for each stream because the interceptor is bound to
 * that stream's origin and request headers.
 */
internal object PlaybackHttpDataSourceFactory {
    fun create(stream: PlaybackUrl): OkHttpDataSource.Factory {
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(PlaybackRedirectInterceptor(stream.url.toHttpUrl(), stream.headers))
            .build()
        return OkHttpDataSource.Factory(client)
    }
}
