// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDateTime
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.*
import org.plainphone.solo.rules.*
import org.plainphone.solo.ui.*
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAppWidgetHost

/** The stock shadow neither deletes nor lists ids, and has no setup screen. */
@Implements(AppWidgetHost::class)
class HostShadow : ShadowAppWidgetHost() {
    @Implementation override fun allocateAppWidgetId(): Int = (last + 1).also { last = it; held += it }
    @Implementation fun deleteAppWidgetId(id: Int) { held -= id }
    @Implementation fun getAppWidgetIds() = held.toIntArray()
    @Implementation fun startAppWidgetConfigureActivityForResult(a: Activity, id: Int, flags: Int, request: Int, options: Bundle?) {
        @Suppress("DEPRECATION") a.startActivityForResult(Intent("setup"), request)
    }

    companion object {
        var last = 10
        val held = mutableSetOf<Int>()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w393dp-h852dp-xhdpi", shadows = [HostShadow::class])
class WidgetTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val now = LocalDateTime.of(2026, 11, 17, 9, 41)
    private val apps = listOf(App("example.brinlo", "Brinlo"), App("example.mossly", "Mossly"))
    private val rules = Rules(true, home = true, favourites = apps.map { it.pkg })
    private var look by mutableStateOf(Look())
    private var gestures = emptyList<String>()
    private val actions = HomeActions({}, {}, {}, { look = it(look) }, { gestures = gestures + it.name },
        { gestures = gestures + "shade" })

    private inner class Fake(val make: (Context) -> View) : FrontWidgets {
        override var revision by mutableIntStateOf(0)
        var made = 0
        override fun name(id: Int) = "Weather $id"
        override fun view(context: Context, id: Int, dark: Boolean, broken: () -> Unit): View = make(context).also { made++ }
        override fun remove(id: Int) { look = look.copy(widgets = look.widgets.filterNot { it.id == id }) }
    }

    @Before fun noIds() = HostShadow.held.clear()

    private fun show(widgets: FrontWidgets?, on: Boolean = true) {
        compose.setContent { LookTheme(look) {
            Launcher(apps, rules, look, now, null, actions, widgets = widgets, widgetsOn = on)
        } }
    }

    @Test fun savedWidgetsAreReadWithCare() {
        val whole = Look(search = false, widgets = listOf(HomeWidget(4, 96), HomeWidget(7, 280)))
        assertEquals(whole, Look.parse(whole.json().toString()))
        fun read(vararg items: Any) = Look.parse(whole.json().put("widgets", JSONArray(items)).toString()).widgets
        fun item(id: Any, height: Any) = JSONObject().put("id", id).put("height", height)
        assertEquals(listOf(HomeWidget(7, 180)), read("no", item("x", 96), item(-1, 96), item(7, 5000)))
        assertEquals(listOf(HomeWidget(1, 96), HomeWidget(2, 96)), read(item(1, 96), item(1, 280), item(2, 96), item(3, 96)))
        assertEquals(whole.copy(widgets = emptyList()), Look.parse(whole.json().put("widgets", "no").toString()))
        assertEquals(emptyList<HomeWidget>(), Look.parse("{}").widgets)
    }

    private val manager get() = shadowOf(AppWidgetManager.getInstance(app))
    private fun info(setup: Boolean) = AppWidgetProviderInfo().apply {
        provider = ComponentName("example.weather", "Small")
        if (setup) configure = ComponentName("example.weather", "Setup")
    }
    private val saved get() = LookStore(app).read().widgets
    private val pending get() = Widgets(app).pending

    private fun picked(info: AppWidgetProviderInfo): WidgetActivity {
        manager.setAllowedToBindAppWidgets(false)
        return Robolectric.buildActivity(WidgetActivity::class.java).setup().get().also {
            it.pick(info)
            assertEquals(setOf(pending), HostShadow.held)
        }
    }

    private fun WidgetActivity.answer(result: Int): Intent = shadowOf(this).run {
        nextStartedActivityForResult.intent.also { receiveResult(it, result, null) }
    }

    @Test fun refusingTheWidgetDeletesItsId() {
        val activity = picked(info(false))
        val asked = activity.answer(Activity.RESULT_CANCELED)
        assertEquals(AppWidgetManager.ACTION_APPWIDGET_BIND, asked.action)
        assertEquals(0, pending)
        assertTrue(HostShadow.held.isEmpty())
        assertTrue(saved.isEmpty())
        assertFalse(activity.isFinishing)
    }

    @Test fun cancellingTheSetupDeletesItsId() {
        val activity = picked(info(true))
        manager.addBoundWidget(pending, info(true))
        activity.answer(Activity.RESULT_OK)
        assertEquals(1, HostShadow.held.size)
        assertEquals("setup", activity.answer(Activity.RESULT_CANCELED).action)
        assertTrue(HostShadow.held.isEmpty())
        assertTrue(saved.isEmpty())
    }

    @Test fun theSetupSurvivesANewProcess() {
        val info = info(true)
        manager.setAllowedToBindAppWidgets(false)
        val first = Robolectric.buildActivity(WidgetActivity::class.java).setup()
        first.get().pick(info)
        val id = pending
        manager.addBoundWidget(id, info)
        first.get().answer(Activity.RESULT_OK)
        val state = Bundle()
        first.pause().stop().saveInstanceState(state)
        // The home screen may start meanwhile. It must leave the id alone.
        Widgets(app).tidy()
        assertEquals(setOf(id), HostShadow.held)
        val second = Robolectric.buildActivity(WidgetActivity::class.java).create(state).start().restoreInstanceState(state).get()
        WidgetActivity::class.java.getDeclaredMethod("onActivityResult", Int::class.java, Int::class.java, Intent::class.java)
            .apply { isAccessible = true }.invoke(second, WidgetActivity.CONFIGURE, Activity.RESULT_OK, null)
        assertEquals(listOf(HomeWidget(id)), saved)
        assertEquals(setOf(id), HostShadow.held)
        assertEquals(0, pending)
        assertTrue(second.isFinishing)
    }

    @Test fun aNewAttemptAndAClosedPickerLeaveNoIdBehind() {
        picked(info(false))
        val second = Robolectric.buildActivity(WidgetActivity::class.java).setup()
        assertTrue(HostShadow.held.isEmpty())
        second.get().pick(info(false))
        assertEquals(1, HostShadow.held.size)
        second.get().finish()
        second.pause().stop().destroy()
        assertTrue(HostShadow.held.isEmpty())
    }

    @Test fun tidyForgetsRemovedAppsAndDeletesStrayIds() {
        val widgets = Widgets(app)
        val kept = widgets.allocate()
        assertTrue(widgets.keep(kept))
        val gone = widgets.allocate()
        assertTrue(widgets.keep(gone))
        assertFalse(widgets.keep(99))
        HostShadow.held -= gone
        HostShadow.held += 77
        widgets.tidy()
        assertEquals(listOf(HomeWidget(kept)), saved)
        assertEquals(setOf(kept), HostShadow.held)
        widgets.remove(kept)
        assertTrue(HostShadow.held.isEmpty())
        assertTrue(saved.isEmpty())
    }

    @Test fun brokenWidgetsBecomeOneLine() {
        val ways = listOf<(Context) -> View>(
            { error("create") },
            { object : View(it) { override fun onMeasure(w: Int, h: Int) = error("measure") } },
            { object : View(it) { override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) = error("layout") } },
            { object : View(it) { override fun onDraw(canvas: Canvas) = throw OutOfMemoryError("draw") } },
        )
        var way by mutableIntStateOf(0)
        compose.setContent { key(way) { LookTheme(look) {
            Launcher(apps, rules, look, now, null, actions, widgets = remember { Fake(ways[way]) })
        } } }
        for (i in ways.indices) {
            compose.runOnIdle {
                look = Look(widgets = listOf(HomeWidget(3)))
                way = i
            }
            compose.waitForIdle()
            compose.onRoot().captureToImage()
            compose.onNodeWithText("Weather 3 can’t be shown").assertIsDisplayed()
            compose.onNodeWithText("Mossly").assertIsDisplayed()
            compose.onNodeWithText("Remove").performClick()
            compose.runOnIdle { assertTrue(look.widgets.isEmpty()) }
            compose.onNodeWithText("Weather 3 can’t be shown").assertDoesNotExist()
        }
    }

    @Test fun aFrontWithoutWidgetsIsUnchanged() {
        val fake = Fake { TextView(it) }
        var widgets by mutableStateOf<FrontWidgets?>(null)
        compose.setContent { LookTheme(look) { Launcher(apps, rules, look, now, null, actions, widgets = widgets) } }
        fun picture() = compose.onRoot().captureToImage().asAndroidBitmap()
        val before = picture()
        compose.runOnIdle { widgets = fake }
        compose.waitForIdle()
        assertTrue(before.sameAs(picture()))
        assertEquals(0, fake.made)
        Widgets(app).tidy()
        assertFalse(app.getSharedPreferences("home_widgets", 0).contains("pending"))
    }

    @Test fun theThirdStartWithoutAPictureLeavesTheWidgetsOut() {
        val store = Store(app)
        store.save(rules)
        LookStore(app).save(Look(widgets = listOf(HomeWidget(3))))
        repeat(2) {
            assertTrue(HomeGuard.starting(app))
            assertTrue(HomeGuard.widgets(app))
        }
        assertTrue(HomeGuard.starting(app))
        assertFalse(HomeGuard.widgets(app))
        assertEquals(rules, store.read())
        // A good start without widgets does not bring them back to crash again.
        HomeGuard.drawn(app)
        HomeGuard.settled(app)
        assertTrue(HomeGuard.starting(app))
        assertFalse(HomeGuard.widgets(app))
        HomeGuard.allowWidgets(app)
        repeat(5) {
            assertTrue(HomeGuard.widgets(app))
            HomeGuard.settled(app)
        }
    }

    @Test fun widgetsThatAreOffAreNotCreated() {
        look = Look(widgets = listOf(HomeWidget(3)))
        val fake = Fake { TextView(it) }
        show(fake, on = false)
        compose.onNodeWithText("Weather 3 can’t be shown").assertIsDisplayed()
        assertEquals(0, fake.made)
    }

    private fun place(y: Float) = Offset(compose.onRoot().fetchSemanticsNode().size.width / 2f, y)

    @Test fun aListInAWidgetAndThePageShareTheDrags() {
        look = Look(widgets = listOf(HomeWidget(3, 280)))
        lateinit var list: ListView
        show(Fake { context ->
            ListView(context).also {
                it.adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, List(12) { i -> "Row $i" })
                list = it
            }
        })
        compose.waitForIdle()
        val spot = IntArray(2)
        compose.runOnIdle { list.getLocationInWindow(spot) }
        val top = spot[1] + 40f
        val bottom = spot[1] + list.height - 40f
        fun up() = compose.onRoot().performTouchInput { swipe(place(bottom), place(top), 300) }
        up()
        compose.runOnIdle { assertTrue(list.firstVisiblePosition > 0 || list.getChildAt(0).top < 0) }
        compose.onNodeWithText("Mossly").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipe(Offset(right - 20f, (top + bottom) / 2), Offset(20f, (top + bottom) / 2), 300) }
        compose.runOnIdle { assertEquals(listOf("CAMERA"), gestures) }
        compose.runOnIdle { list.setSelection(11) }
        compose.waitForIdle()
        compose.runOnIdle { assertFalse(list.canScrollList(1)) }
        up()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithText("Adjust").assertIsDisplayed()
    }

    @Test fun holdingAWidgetOpensItsChoices() {
        look = Look(widgets = listOf(HomeWidget(3), HomeWidget(4)))
        val views = mutableListOf<View>()
        var clicks = 0
        show(Fake { context -> TextView(context).apply { setOnClickListener { clicks++ } }.also(views::add) })
        compose.waitForIdle()
        val spot = IntArray(2)
        compose.runOnIdle { views[0].getLocationInWindow(spot) }
        val middle = spot[1] + views[0].height / 2f
        compose.onRoot().performTouchInput { click(place(middle)) }
        compose.runOnIdle { assertEquals(1, clicks) }
        compose.onRoot().performTouchInput { down(place(middle)) }
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Weather 3").assertIsDisplayed()
        compose.onNodeWithText("High").performClick()
        compose.onNodeWithText("Move down").performClick()
        compose.runOnIdle {
            assertEquals(listOf(HomeWidget(4), HomeWidget(3, 280)), look.widgets)
            assertEquals(1, clicks)
            assertTrue(gestures.isEmpty())
        }
    }

    @Test fun thePickerGroupsAndSearches() {
        fun choice(pkg: String, app: String, label: String) =
            WidgetChoice(AppWidgetProviderInfo().apply { provider = ComponentName(pkg, label) }, app, label)
        var got: AppWidgetProviderInfo? = null
        val list = listOf(choice("w", "Weather", "Today"), choice("c", "Calendar", "Agenda"), choice("w", "Weather", "Week"))
        compose.setContent { SoloTheme { WidgetPicker(list, {}) { got = it } } }
        compose.onAllNodesWithText("Weather").assertCountEquals(1)
        compose.onNode(hasSetTextAction()).performTextInput("weath")
        compose.onNodeWithText("Agenda").assertDoesNotExist()
        compose.onNodeWithText("Week").performClick()
        compose.runOnIdle { assertEquals("Week", got?.provider?.className) }
    }

    @Test fun settingsChangeWidgets() {
        look = Look(widgets = listOf(HomeWidget(3), HomeWidget(4)))
        var tried = false
        compose.setContent { SoloTheme { Page {
            WidgetSettings(look, remember { Fake { TextView(it) } }, false, { look = it(look) }, { tried = true }) {}
        } } }
        compose.onNodeWithText("There is room for two. Take one away first.").assertExists()
        compose.onNodeWithText("Try again").performClick()
        compose.onAllNodesWithText("Low")[1].performScrollTo().performClick()
        compose.onAllNodesWithText("Remove")[0].performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(tried)
            assertEquals(listOf(HomeWidget(4, 96)), look.widgets)
        }
        compose.onNodeWithText("Add a widget").assertExists()
    }

    @Test @Config(qualifiers = "da-w412dp-h915dp-notnight-xxhdpi") fun pictures() {
        look = Look(widgets = listOf(HomeWidget(3), HomeWidget(4)))
        val fake = object : FrontWidgets {
            override val revision = 0
            override fun name(id: Int) = if (id == 3) "Vejr · I dag" else "Kalender · Dagens aftaler"
            override fun view(context: Context, id: Int, dark: Boolean, broken: () -> Unit): View {
                check(id == 3)
                return TextView(context).apply { text = "Let skyet, 7°"; textSize = 24f; setBackgroundColor(0xffdde4dd.toInt()) }
            }
            override fun remove(id: Int) = Unit
        }
        var settings by mutableStateOf(false)
        compose.setContent { LookTheme(look) {
            if (settings) Page { WidgetSettings(look, fake, true, {}, {}) {} }
            else Launcher(apps, rules, look, now, null, actions, widgets = fake)
        } }
        val dir = File("build/launcher").apply { mkdirs() }
        for (shot in listOf("7-widgets", "8-widgets-tilpas")) {
            compose.runOnIdle { settings = shot.startsWith("8") }
            compose.waitForIdle()
            File(dir, "$shot.png").outputStream().use {
                assertTrue(compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
    }

    @Test fun theHomeScreenOpensWithAWidgetWhoseAppIsGone() {
        Store(app).save(rules.copy(setup = true))
        val widgets = Widgets(app)
        assertTrue(widgets.keep(widgets.allocate()))
        HostShadow.held.clear()
        val home = Robolectric.buildActivity(HomeActivity::class.java).setup()
        compose.waitForIdle()
        assertTrue(saved.isEmpty())
        home.pause().stop().destroy()
    }
}
