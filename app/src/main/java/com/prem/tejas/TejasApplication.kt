package com.prem.tejas

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.prem.tejas.ai.modelmanager.domain.runtime.RuntimeLifecycleCoordinator
import com.prem.tejas.core.lifecycle.AppForegroundStateTracker
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class TejasApplication : Application() {

    @Inject
    lateinit var runtimeLifecycleCoordinator: RuntimeLifecycleCoordinator

    private var foregroundTracker: AppForegroundStateTracker? = null

    private val activityLifecycleCallbacks = object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) {
            foregroundTracker?.onActivityStarted()
        }
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) {
            foregroundTracker?.onActivityStopped(
                isChangingConfigurations = activity.isChangingConfigurations
            )
        }
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        foregroundTracker = AppForegroundStateTracker(runtimeLifecycleCoordinator)
        registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
    }

    override fun onTerminate() {
        unregisterActivityLifecycleCallbacks(activityLifecycleCallbacks)
        super.onTerminate()
    }
}

