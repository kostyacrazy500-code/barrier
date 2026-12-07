package com.barrier.app.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class InstalledApp(
    val pkg: String,
    val label: String,
    val icon: Drawable?
)

object AppsRepository {
    @Volatile
    private var cached: List<InstalledApp>? = null

    fun load(context: Context, force: Boolean = false): List<InstalledApp> {
        cached?.let { if (!force) return it }

        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)

        val unique = LinkedHashMap<String, InstalledApp>()
        for (info in resolved) {
            val pkg = info.activityInfo.packageName
            if (pkg == context.packageName || unique.containsKey(pkg)) continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
            unique[pkg] = InstalledApp(pkg, label, icon)
        }

        val list = unique.values.sortedBy { it.label.lowercase() }
        cached = list
        return list
    }
}
