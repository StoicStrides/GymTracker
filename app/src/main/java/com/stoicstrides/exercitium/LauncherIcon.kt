package com.stoicstrides.exercitium

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.stoicstrides.exercitium.data.settings.ThemeFamily

/** Shows the launcher icon matching the theme, by switching between two launcher entries. */
object LauncherIcon {

    fun aliasFor(family: ThemeFamily): String = when (family) {
        ThemeFamily.DARK_ACADEMIA -> "com.stoicstrides.exercitium.LauncherAcademia"
        ThemeFamily.CANDY_PINK -> "com.stoicstrides.exercitium.LauncherCandy"
        ThemeFamily.ABYSS -> "com.stoicstrides.exercitium.LauncherAbyss"
        ThemeFamily.RIBBON -> "com.stoicstrides.exercitium.LauncherRibbon"
    }

    fun apply(context: Context, family: ThemeFamily) {
        val prefs = context.getSharedPreferences("launcher_icon", Context.MODE_PRIVATE)
        if (prefs.getString("family", ThemeFamily.DARK_ACADEMIA.name) == family.name) return
        val pm = context.packageManager
        val want = ComponentName(context.packageName, aliasFor(family))
        // Enable the new entry before disabling the old one, so there is always one to tap.
        pm.setComponentEnabledSetting(want, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        ThemeFamily.entries.filter { it != family }.forEach {
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, aliasFor(it)),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        prefs.edit().putString("family", family.name).apply()
    }
}
