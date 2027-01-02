// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import java.time.ZonedDateTime

const val BROWSER = "org.plainphone.browser"

/** Plainphone Browser, signed with the same key as this app. Another app with its name is refused. */
fun Context.isBrowserApp(pkg: String?) = pkg == BROWSER && runCatching {
    packageManager.checkSignatures(packageName, pkg) == PackageManager.SIGNATURE_MATCH
}.getOrDefault(false)

/** Tells Plainphone Browser whether there is a pause now, and for which apps. Nothing can be changed from here. */
class RulesProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        if (method != "now" || !context.isBrowserApp(callingPackage)) return null
        val rules = Store(context).read()
        val time = ZonedDateTime.now()
        return Bundle().apply {
            putBoolean("on", rules.enabled)
            putBoolean("now", rules.enabled && rules.inSchedule(time))
            if (rules.enabled) rules.untilSchedule(time)?.let { putLong("next", it) }
            putStringArray("picked", rules.picked.toTypedArray())
            putInt("seconds", rules.seconds)
            putInt("minutes", rules.minutes)
            putBoolean("ask", rules.ask)
        }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}
