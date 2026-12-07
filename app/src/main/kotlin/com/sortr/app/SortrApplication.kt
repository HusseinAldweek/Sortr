package com.sortr.app

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.faces.AppVisibility
import com.sortr.app.faces.ScanNotifications
import com.sortr.app.goal.GoalNotifications
import com.sortr.app.image.FaceCropFetcher
import com.sortr.app.image.FaceCropKeyer
import com.sortr.app.image.MediaThumbnailFetcher
import com.sortr.app.image.MediaThumbnailKeyer
import com.sortr.app.media.LocationFreeCopies
import com.sortr.app.vault.VaultLock
import com.sortr.app.widget.WidgetUpdater
import com.sortr.data.faces.FaceCropLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SortrApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    @Inject
    lateinit var vaultLock: VaultLock

    @Inject
    lateinit var appVisibility: AppVisibility

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var faceCropLoader: FaceCropLoader

    @Inject
    lateinit var widgetUpdater: WidgetUpdater

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        // First, so even a crash during start-up leaves a report (kept on the phone only).
        ProblemLog.install(this)
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            // Test builds only: note slow disk or network work on the main thread in the log.
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectLeakedSqlLiteObjects().penaltyLog().build())
        }
        // Lock the vault whenever the app leaves the screen.
        ProcessLifecycleOwner.get().lifecycle.addObserver(vaultLock)
        // The background scan pauses on battery once Sortr has been left for a while.
        ProcessLifecycleOwner.get().lifecycle.addObserver(appVisibility)
        ScanNotifications.createChannel(this)
        GoalNotifications.createChannel(this)
        widgetUpdater.start()
        // Copies shared without location in an earlier run have been read by now.
        Thread { LocationFreeCopies.clear(this) }.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(MediaThumbnailKeyer())
                add(MediaThumbnailFetcher.Factory(contentResolver))
                add(FaceCropKeyer())
                add(FaceCropFetcher.Factory(faceCropLoader))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            // Every image is already a local file, so a disk cache would only duplicate them.
            // Face pictures have their own small cache (FaceCropLoader).
            .diskCache(null)
            .crossfade(true)
            .build()
}
