package com.daylink.app.di

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.util.DebugLogger
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

/**
 * T173: Hilt module for Coil ImageLoader configuration
 *
 * Features:
 * - Memory cache: 128MB (25% of available memory)
 * - Disk cache: 512MB (10% of disk space)
 * - OkHttp integration for auth headers
 * - Crossfade transitions for smooth loading
 * - Debug logging in debug builds
 *
 * Performance goals:
 * - <500ms image load from cache
 * - <3s image load from network
 * - >80% cache hit rate for frequently accessed images
 */
@Module
@InstallIn(SingletonComponent::class)
object ImageLoadingModule {

    /**
     * Provides configured Coil ImageLoader with caching and OkHttp integration
     *
     * Cache configuration:
     * - Memory cache: 128MB (optimized for avatar images and project thumbnails)
     * - Disk cache: 512MB (persistent across app restarts)
     *
     * @param context Application context
     * @param okHttpClient OkHttpClient with auth interceptors for authenticated image requests
     * @return Configured ImageLoader singleton
     */
    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient
    ): ImageLoader {
        return ImageLoader.Builder(context)
            // Memory cache configuration (128MB)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25) // 25% of available memory (~128MB on 512MB device)
                    .build()
            }
            // Disk cache configuration (512MB)
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(512L * 1024 * 1024) // 512MB
                    .build()
            }
            // OkHttp integration for auth headers
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
            }
            // Crossfade transition for smooth loading
            .crossfade(true)
            // Debug logging in debug builds
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
                    (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                ) {
                    logger(DebugLogger())
                }
            }
            .build()
    }
}
