package me.bmax.apatch.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import me.zhanghai.android.appiconloader.coil3.AppIconFetcher as CoilAppIconFetcher

internal data class AppIconRequest(val packageInfo: PackageInfo, val normalize: Boolean)

internal class AppIconFetcher(
    private val context: Context,
    private val applicationInfo: ApplicationInfo,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        return ImageFetchResult(
            image = applicationInfo.loadIcon(context.packageManager).asImage(),
            isSampled = false,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<AppIconRequest> {
        private val normalizedIconFetcher by lazy {
            val iconSize = context.resources.getDimensionPixelSize(android.R.dimen.app_icon_size)
            CoilAppIconFetcher.Factory(iconSize, false, context)
        }

        override fun create(
            data: AppIconRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher? {
            val applicationInfo = data.packageInfo.applicationInfo ?: return null
            return if (data.normalize) {
                normalizedIconFetcher.create(data.packageInfo, options, imageLoader)
            } else {
                AppIconFetcher(context, applicationInfo)
            }
        }
    }
}

internal class AppIconKeyer : Keyer<AppIconRequest> {
    override fun key(data: AppIconRequest, options: Options): String {
        val info = data.packageInfo
        return "${info.packageName}:${info.applicationInfo?.uid}:${info.lastUpdateTime}:${data.normalize}"
    }
}
