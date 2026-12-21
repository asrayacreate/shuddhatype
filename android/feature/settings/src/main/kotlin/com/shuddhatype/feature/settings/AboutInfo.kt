package com.shuddhatype.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Who makes ShuddhaType, for the About page. The names are the same in every language, so they
 * are not translated messages. The website is shown as text to read or copy: the app itself
 * opens no web page.
 */
internal object AboutInfo {
    const val DEVELOPER = "Prerak Multipurpose Pvt. Ltd."
    const val WEBSITE = "www.prerakmultipurpose.com"

    /** The app's name as the phone shows it under the icon. */
    fun appName(context: Context): String = context.applicationInfo.loadLabel(context.packageManager).toString()

    /** The version of the installed app, or "" if the phone would not say. */
    fun versionName(context: Context): String = try {
        val manager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(context.packageName, 0)
        }
        info.versionName.orEmpty()
    } catch (_: PackageManager.NameNotFoundException) {
        ""
    }
}
