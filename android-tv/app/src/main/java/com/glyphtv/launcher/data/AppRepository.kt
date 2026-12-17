package com.glyphtv.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import java.util.Locale

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isTvNative: Boolean
)

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    fun loadInstalledApps(includeSideloaded: Boolean): List<InstalledApp> {
        val selfPkg = context.packageName
        val map = LinkedHashMap<String, InstalledApp>()

        // 1. Android TV Leanback apps (highest priority)
        val tvIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val tvResolve = pm.queryIntentActivities(tvIntent, 0)
        for (ri in tvResolve) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == selfPkg || map.containsKey(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            val icon = runCatching { ri.loadIcon(pm) }.getOrNull()
            map[pkg] = InstalledApp(pkg, label, icon, isTvNative = true)
        }

        // 2. Sideloaded standard Android apps (SmartTube, browsers, utilities, etc.)
        if (includeSideloaded) {
            val mobileIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val mobileResolve = pm.queryIntentActivities(mobileIntent, 0)
            for (ri in mobileResolve) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == selfPkg || map.containsKey(pkg)) continue
                val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
                val icon = runCatching { ri.loadIcon(pm) }.getOrNull()
                map[pkg] = InstalledApp(pkg, label, icon, isTvNative = false)
            }
        }

        return map.values.sortedBy { it.label.lowercase(Locale("tr", "TR")) }
    }

    /**
     * Seeds sensible initial favorites on first run from whatever streaming apps are already installed.
     */
    fun seedInitialPins(apps: List<InstalledApp>): List<String> {
        val preferredOrder = listOf(
            "com.teamsmart.videomanager.tv", // SmartTube
            "com.liskovsoft.smarttubetv",
            "com.google.android.youtube.tv",
            "com.netflix.ninja",
            "com.stremio.one",
            "com.spotify.tv.android",
            "com.amazon.amazonvideo.livingroom",
            "com.disney.disneyplus",
            "com.blu.tv",
            "com.mubi.androidtv",
            "com.plexapp.android",
            "org.xbmc.kodi",
            "org.videolan.vlc"
        )
        val installedSet = apps.map { it.packageName }.toSet()
        val picked = mutableListOf<String>()

        for (pkg in preferredOrder) {
            if (pkg in installedSet && picked.size < MAX_PINNED) {
                picked.add(pkg)
            }
        }
        // Fill remaining slots up to 6 with native TV apps
        for (app in apps) {
            if (picked.size >= MAX_PINNED) break
            if (app.isTvNative && app.packageName !in picked) {
                picked.add(app.packageName)
            }
        }
        for (app in apps) {
            if (picked.size >= MAX_PINNED) break
            if (app.packageName !in picked) {
                picked.add(app.packageName)
            }
        }
        return picked
    }

    fun launchApp(packageName: String): Boolean {
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppDetails(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    companion object {
        const val MAX_PINNED = 6
    }
}
