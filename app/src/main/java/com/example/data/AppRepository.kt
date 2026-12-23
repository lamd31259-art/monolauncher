package com.example.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.util.LruCache
import com.example.model.InstalledApp
import com.example.model.LauncherItem
import java.text.Collator
import java.util.Locale

class AppRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val selfPackage: String = context.packageName

    private val iconCache = LruCache<String, Drawable>(64)

    fun getInstalledApps(includeIcons: Boolean): List<InstalledApp> {
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved: List<ResolveInfo> = try {
            packageManager.queryIntentActivities(mainIntent, 0)
        } catch (_: Exception) {
            emptyList()
        }

        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }

        return resolved
            .filter { info ->
                val pkg = info.activityInfo?.packageName
                !pkg.isNullOrEmpty() && pkg != selfPackage
            }
            .map { info ->
                val activity = info.activityInfo
                val pkg = activity.packageName
                val cls = activity.name
                val label = try {
                    info.loadLabel(packageManager)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
                } catch (_: Exception) {
                    pkg
                }
                val icon = if (includeIcons) {
                    loadAppIcon(pkg, cls, info)
                } else {
                    null
                }
                InstalledApp(
                    label = label,
                    packageName = pkg,
                    className = cls,
                    icon = icon
                )
            }
            .distinctBy { "${it.packageName}/${it.className}" }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    fun getAppLabel(packageName: String, className: String): String? {
        if (packageName.isEmpty()) return null
        return try {
            if (className.isNotEmpty()) {
                val component = ComponentName(packageName, className)
                val info = packageManager.getActivityInfo(component, 0)
                info.loadLabel(packageManager)?.toString()?.trim()
            } else {
                val info = packageManager.getApplicationInfo(packageName, 0)
                packageManager.getApplicationLabel(info)?.toString()?.trim()
            }
        } catch (_: Exception) {
            try {
                val info = packageManager.getApplicationInfo(packageName, 0)
                packageManager.getApplicationLabel(info)?.toString()?.trim()
            } catch (_: Exception) {
                null
            }
        }
    }

    fun isItemAvailable(item: LauncherItem): Boolean {
        if (!item.isLinked) return false
        return resolveLaunchIntent(item.packageName, item.className) != null
    }

    fun launchItem(item: LauncherItem): Boolean {
        if (!item.isLinked) return false
        return launchApp(item.packageName, item.className)
    }

    fun launchApp(packageName: String, className: String): Boolean {
        val intent = resolveLaunchIntent(packageName, className) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun findBestMatch(apps: List<InstalledApp>, keywords: List<String>): InstalledApp? {
        for (keyword in keywords) {
            val lowerKey = keyword.lowercase(Locale.US)
            val exactLabel = apps.firstOrNull { it.label.lowercase(Locale.US) == lowerKey }
            if (exactLabel != null) return exactLabel
            val labelMatch = apps.firstOrNull { it.label.lowercase(Locale.US).contains(lowerKey) }
            if (labelMatch != null) return labelMatch
            val pkgMatch = apps.firstOrNull { it.packageName.lowercase(Locale.US).contains(lowerKey) }
            if (pkgMatch != null) return pkgMatch
        }
        return null
    }

    private fun resolveLaunchIntent(packageName: String, className: String): Intent? {
        if (className.isNotEmpty()) {
            val explicit = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(packageName, className)
            }
            val matches = try {
                packageManager.queryIntentActivities(explicit, 0)
            } catch (_: Exception) {
                emptyList()
            }
            if (matches.isNotEmpty()) return explicit
        }
        return try {
            packageManager.getLaunchIntentForPackage(packageName)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadAppIcon(pkg: String, cls: String, info: ResolveInfo): Drawable? {
        val cacheKey = "$pkg/$cls"
        val cached = iconCache.get(cacheKey)
        if (cached != null) return cached
        val loaded = try {
            info.loadIcon(packageManager)
        } catch (_: Exception) {
            null
        }
        if (loaded != null) {
            iconCache.put(cacheKey, loaded)
        }
        return loaded
    }
}
