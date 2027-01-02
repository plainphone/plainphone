// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.*
import org.plainphone.solo.pause.Pause
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.time.*
import org.plainphone.solo.ui.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StoreScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Test @Config(qualifiers = "en-rGB-w360dp-h640dp-notnight-xxhdpi") fun en() = capture("en")
    @Test @Config(qualifiers = "da-w360dp-h640dp-notnight-xxhdpi") fun da() = capture("da")
    @Test @Config(qualifiers = "sv-w360dp-h640dp-notnight-xxhdpi") fun sv() = capture("sv")
    @Test @Config(qualifiers = "nb-w360dp-h640dp-notnight-xxhdpi") fun nb() = capture("nb")
    @Test @Config(qualifiers = "de-w360dp-h640dp-notnight-xxhdpi") fun de() = capture("de")
    @Test @Config(qualifiers = "fr-w360dp-h640dp-notnight-xxhdpi") fun fr() = capture("fr")

    private fun capture(lang: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(lang, context.resources.configuration.locales[0].language)
        val dir = File("build/store/$lang").apply { mkdirs() }
        val screens = mapOf(
            "01-home" to R.string.search, "02-all-apps" to R.string.adjust, "03-pause" to R.string.moment,
            "04-limits" to R.string.search, "05-screen-time" to R.string.today, "06-look" to R.string.search,
        )
        val apps = listOf("Brinlo", "Daynest", "Lumiope", "Mossly", "Pipora", "Sundot")
            .map { App("example.${it.lowercase()}", it) }
        val travel = mapOf("da" to "Rejse", "sv" to "Resor", "nb" to "Reise", "de" to "Reise", "fr" to "Voyage")
        val folder = Folder("a", travel[lang] ?: "Travel", listOf(apps[1].pkg, apps[4].pkg))
        val look = Look(shade = Shade.LIGHT, folders = listOf(folder))
        val rules = Rules(true, setOf(apps[1].pkg, apps[4].pkg), setup = true, home = true,
            favourites = listOf(apps[0].pkg, apps[2].pkg, apps[3].pkg, folder.key))
        val limited = rules.copy(limits = mapOf(apps[0].pkg to 30, apps[2].pkg to 20))
        val used = mapOf(apps[0].pkg to 18 * 60_000L, apps[2].pkg to 20 * 60_000L)
        val now = LocalDateTime.of(2026, 11, 17, 9, 41)
        val today = now.toLocalDate()
        val days = listOf(42L, 65L, 34L, 49L, 72L, 54L, 63L).mapIndexed { i, minutes ->
            today.minusDays(i.toLong()) to Day(minutes, listOf(8, 14, 7, 11, 12, 9, 15)[i])
        }.toMap()
        val report = Report(today, days, listOf(apps[0].name to 25L, apps[2].name to 17L))
        var screen by mutableStateOf(screens.keys.first())
        compose.setContent {
            val summary = pluralStringResource(R.plurals.summary_today, 8, 42, 8)
            @Composable fun Front(look: Look, rules: Rules, start: List<String> = emptyList()) = LookTheme(look) {
                Launcher(apps, rules, look, now, summary, HomeActions(), start = start, used = used)
            }
            key(screen) {
                when (screen) {
                    "01-home" -> Front(look, rules)
                    "02-all-apps" -> Front(look, rules, listOf("apps"))
                    "03-pause" -> SoloTheme(dark = false) { Pause(apps[1].name, rules, 3, true, {}) {} }
                    "04-limits" -> Front(look, limited)
                    "05-screen-time" -> SoloTheme(dark = false) {
                        Page {
                            PageTitle(stringResource(R.string.time)) {}
                            TimeScreen(report)
                        }
                    }
                    "06-look" -> Front(look.copy(shade = Shade.DARK, palette = Palette.SAGE), rules)
                }
            }
        }
        compose.waitUntil(15000) {
            compose.onAllNodes(hasText(context.getString(R.string.search))).fetchSemanticsNodes().isNotEmpty()
        }
        for ((name, label) in screens) {
            compose.mainClock.autoAdvance = name != "03-pause"
            compose.runOnIdle {
                screen = name
                Snapshot.sendApplyNotifications()
            }
            if (!compose.mainClock.autoAdvance) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(4000)
            }
            compose.waitForIdle()
            compose.onNodeWithText(context.getString(label)).assertIsDisplayed()
            if (name == "04-limits") {
                compose.onNodeWithText(context.resources.getQuantityString(R.plurals.minutes_left, 12, 12)).assertIsDisplayed()
            }
            val bitmap = framed(compose.onRoot().captureToImage().asAndroidBitmap(), headings.getValue(lang)[screens.keys.indexOf(name)], name == "06-look")
            val file = File(dir, "$name.png")
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            if (name == "03-pause") {
                assertFalse(file.path, file.readBytes().contentEquals(File(dir, "02-all-apps.png").readBytes()))
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            assertEquals(file.path, 1080, bounds.outWidth)
            assertEquals(file.path, 1920, bounds.outHeight)
            // Google Play wants no alpha channel: colour type 2 in the PNG header is plain RGB.
            assertEquals(file.path, 2, file.readBytes()[25].toInt())
        }
    }

    /** The heading takes the top sixth; the untouched screen fills the rest. */
    private fun framed(screen: Bitmap, heading: String, dark: Boolean): Bitmap {
        val out = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(if (dark) 0xFF22302A.toInt() else 0xFFE4E7EA.toInt())
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0xFFE3E9E5.toInt() else 0xFF17191C.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, 500, false)
            textSize = 60f
        }
        while (text.measureText(heading) > 960) text.textSize -= 1
        assertTrue(heading, text.textSize >= 48)
        canvas.drawText(heading, 540f, 180f, text)
        val target = RectF(99f, 300f, 981f, 1868f)
        val path = Path().apply { addRoundRect(target, 36f, 36f, Path.Direction.CW) }
        canvas.clipPath(path)
        canvas.drawBitmap(screen, null, target, Paint(Paint.FILTER_BITMAP_FLAG))
        out.setHasAlpha(false)
        return out
    }

    private val headings = mapOf(
        "en" to listOf("A calm home screen for your apps", "Find every app by letter", "Take a pause before you open",
            "See how many minutes are left", "Your numbers stay on your phone", "Light or dark, colour and text size"),
        "da" to listOf("En rolig forside med dine apps", "Find alle apps efter bogstav", "Tag en pause, før du åbner",
            "Se, hvor mange minutter der er igen", "Dine tal bliver på telefonen", "Lys eller mørk, farve og tekststørrelse"),
        "sv" to listOf("En lugn startskärm med dina appar", "Alla appar i bokstavsordning", "Ta en paus innan du öppnar",
            "Se hur många minuter du har kvar", "Dina siffror stannar i telefonen", "Ljust eller mörkt, färg och textstorlek"),
        "nb" to listOf("En rolig startskjerm med appene dine", "Alle apper i alfabetisk rekkefølge", "Ta en pause før du åpner",
            "Se hvor mange minutter du har igjen", "Tallene dine blir på telefonen", "Lyst eller mørkt, farge og tekststørrelse"),
        "de" to listOf("Ein ruhiger Startbildschirm", "Alle Apps nach Buchstaben", "Eine Pause vor dem Öffnen",
            "Sieh, wie viele Minuten bleiben", "Deine Zahlen bleiben auf dem Handy", "Hell oder dunkel, Farbe, Textgröße"),
        "fr" to listOf("Un écran d’accueil calme", "Toutes vos applis de A à Z", "Une pause avant d’ouvrir",
            "Voyez les minutes qui restent", "Vos chiffres restent sur le téléphone", "Clair ou sombre, couleur, taille"),
    )
}
