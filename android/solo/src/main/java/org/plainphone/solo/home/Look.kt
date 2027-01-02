// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import org.plainphone.solo.ui.Palette

enum class Shade { SYSTEM, LIGHT, DARK }

/** The hand that holds the phone. */
enum class Hand { BOTH, LEFT, RIGHT }

enum class Gesture { NONE, PHONE, MESSAGES, CAMERA, TIME }

data class Folder(val id: String, val name: String, val apps: List<String> = emptyList()) {
    val key get() = PREFIX + id

    companion object {
        const val PREFIX = "folder:"
        const val ERRANDS = "errands"
    }
}

/** A widget on the front, with its height in dp. */
data class HomeWidget(val id: Int, val height: Int = heights[1]) {
    companion object {
        const val MAX = 2
        val heights = listOf(96, 180, 280)
    }
}

/** One line of at most [most] characters, without half an emoji at the end. */
fun String.short(most: Int) = replace('\n', ' ').take(most).dropLastWhile { it.isHighSurrogate() }

/** What a full line becomes when it is changed to [new]. Typing in the middle never pushes the end out. */
fun String.typed(new: String, most: Int) = if (new.length <= most || new.startsWith(this)) new.short(most) else this

/** How the home screen looks. What is paused, and what is on the front, stays in Rules. */
data class Look(
    val shade: Shade = Shade.SYSTEM,
    val palette: Palette = Palette.GRAPHITE,
    val scale: Int = 100,
    val names: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    val folders: List<Folder> = emptyList(),
    val left: Gesture = Gesture.CAMERA,
    val right: Gesture = Gesture.PHONE,
    val search: Boolean = true,
    val widgets: List<HomeWidget> = emptyList(),
    val errands: List<String> = emptyList(),
    val remember: Boolean = false,
    val note: String = "",
    val instead: List<String> = emptyList(),
    val hand: Hand = Hand.BOTH,
) {
    /** The apps that never pause. A copy in another profile does not free the one in this profile. */
    val free get() = errands.filter { '@' !in it }.mapTo(HashSet()) { it.substringBefore('/') }

    fun rename(id: String, name: String) =
        copy(names = if (name.isBlank()) names - id else names + (id to name.trim()))

    fun hide(id: String, hide: Boolean) = copy(hidden = if (hide) hidden + id else hidden - id)

    fun hold(folder: String, app: String, on: Boolean): Look {
        fun List<String>.with() = if (on) (this + app).distinct() else this - app
        return if (folder == Folder.ERRANDS) copy(errands = errands.with())
        else copy(folders = folders.map { if (it.id == folder) it.copy(apps = it.apps.with()) else it })
    }

    fun write(text: String) = copy(note = text.short(NOTE))

    fun suggest(list: List<String>) =
        copy(instead = list.map { it.short(SUGGESTION).trim() }.filter { it.isNotEmpty() }.take(SUGGESTIONS))

    fun put(folder: Folder) = copy(folders = if (folders.any { it.id == folder.id }) {
        folders.map { if (it.id == folder.id) folder else it }
    } else folders + folder)

    fun json(): JSONObject = JSONObject().put("shade", shade.name).put("palette", palette.name).put("scale", scale)
        .put("names", JSONObject(names)).put("hidden", JSONArray(hidden))
        .put("folders", JSONArray(folders.map {
            JSONObject().put("id", it.id).put("name", it.name).put("apps", JSONArray(it.apps))
        })).put("left", left.name).put("right", right.name).put("search", search)
        .put("widgets", JSONArray(widgets.map { JSONObject().put("id", it.id).put("height", it.height) }))
        .put("errands", JSONArray(errands)).put("remember", remember).put("note", note)
        .put("instead", JSONArray(instead)).put("hand", hand.name)

    companion object {
        val scales = listOf(100, 120, 140)
        const val MOST = 500
        const val NOTE = 120
        const val SUGGESTIONS = 5
        const val SUGGESTION = 60
        private const val LONGEST = 100

        /** One missing or unreadable value falls back to [d] and leaves the rest alone. */
        fun parse(text: String?, d: Look = Look()): Look {
            val o = runCatching { JSONObject(text.orEmpty()) }.getOrNull() ?: return Look()
            fun <T> field(default: T, read: () -> T) = runCatching(read).getOrDefault(default)
            fun JSONArray.strings() = List(minOf(length(), MOST)) { getString(it) }
            return Look(
                shade = field(d.shade) { Shade.valueOf(o.getString("shade")) },
                palette = field(d.palette) { Palette.valueOf(o.getString("palette")) },
                scale = field(d.scale) { o.getInt("scale").also { require(it in scales) } },
                names = field(d.names) { o.getJSONObject("names").let { n -> n.keys().asSequence().take(MOST).associateWith { n.getString(it).take(LONGEST) } } },
                hidden = field(d.hidden) { o.getJSONArray("hidden").strings().toSet() },
                folders = field(d.folders) {
                    val list = o.getJSONArray("folders")
                    List(minOf(list.length(), MOST)) { list.getJSONObject(it) }.map {
                        Folder(it.getString("id"), it.getString("name").take(LONGEST), it.getJSONArray("apps").strings())
                    }.distinctBy { it.id }
                },
                left = field(d.left) { Gesture.valueOf(o.getString("left")) },
                right = field(d.right) { Gesture.valueOf(o.getString("right")) },
                search = field(d.search) { o.getBoolean("search") },
                widgets = field(d.widgets) {
                    val list = o.getJSONArray("widgets")
                    List(list.length()) { list.optJSONObject(it) }.mapNotNull { w ->
                        val id = w?.optInt("id") ?: 0
                        val height = w?.optInt("height")?.takeIf { it in HomeWidget.heights } ?: HomeWidget.heights[1]
                        if (id > 0) HomeWidget(id, height) else null
                    }.distinctBy { it.id }.take(HomeWidget.MAX)
                },
                errands = field(d.errands) { o.getJSONArray("errands").strings().distinct() },
                remember = field(d.remember) { o.getBoolean("remember") },
                note = field(d.note) { o.getString("note").short(NOTE) },
                instead = field(d.instead) { d.suggest(o.getJSONArray("instead").strings()).instead },
                hand = field(d.hand) { Hand.valueOf(o.getString("hand")) },
            )
        }
    }
}

class LookStore(context: Context) {
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    fun read() = Look.parse(prefs.getString("look", null))

    fun save(look: Look) = prefs.edit { putString("look", look.json().toString()) }

    fun observe(change: (Look) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == "look") change(read()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}
