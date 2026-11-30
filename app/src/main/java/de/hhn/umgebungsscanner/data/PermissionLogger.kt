package de.hhn.umgebungsscanner.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Protokolliert jede Interaktion mit einer Permission in die Datei permissions.log
 * im internen Speicher der App. Format und Ereignisse: siehe README, Abschnitt "Permission-Protokoll".
 */
class PermissionLogger(context: Context) {

    private val appContext = context.applicationContext
    fun log(permission: String, event: String) {
        val zeit = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.GERMANY).format(Date())
        val recht = permission.removePrefix("android.permission.")
        val datei = File(appContext.filesDir, "permissions.log")
        datei.appendText("$zeit | $recht | $event\n")
    }
}
