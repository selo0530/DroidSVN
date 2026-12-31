package com.droidsvn.app.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives Android's ACTION_MY_PACKAGE_REPLACED broadcast immediately after DroidSVN updates
 * itself, cleans up temporary update artifacts, and relaunches the app automatically.
 */
class AppPackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        AppUpdateManager(context.applicationContext).onPackageReplaced()
    }
}
