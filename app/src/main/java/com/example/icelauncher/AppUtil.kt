package com.example.icelauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo

object AppUtil {

    fun load(ctx: Context): List<ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return ctx.packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .sortedBy { label(ctx, it).lowercase() }
    }

    fun label(ctx: Context, app: ResolveInfo): String =
        app.loadLabel(ctx.packageManager).toString()

    fun find(ctx: Context, apps: List<ResolveInfo>, name: String): ResolveInfo? =
        apps.firstOrNull { label(ctx, it).equals(name, ignoreCase = true) }
            ?: apps.firstOrNull { label(ctx, it).contains(name, ignoreCase = true) }

    fun open(ctx: Context, app: ResolveInfo) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(app.activityInfo.packageName, app.activityInfo.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        ctx.startActivity(intent)
    }

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()
}
