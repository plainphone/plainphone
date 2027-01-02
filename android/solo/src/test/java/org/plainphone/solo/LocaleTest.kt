// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class LocaleTest {
    @Test fun allStringsHaveMatchingArguments() {
        fun strings(suffix: String): Map<String, List<String>> {
            val xml = File("src/main/res/values$suffix/strings.xml")
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml)
                .getElementsByTagName("*")
            return (0 until nodes.length).mapNotNull { i ->
                val el = nodes.item(i) as Element
                if (el.tagName != "string" && el.tagName != "item") return@mapNotNull null
                check(el.textContent.isNotBlank())
                val name = if (el.tagName == "string") el.getAttribute("name") else
                    (el.parentNode as Element).getAttribute("name") + "." + el.getAttribute("quantity")
                name to Regex("""%[0-9]+[$][ds]""")
                    .findAll(el.textContent).map { it.value }.sorted().toList()
            }.toMap()
        }
        val english = strings("")
        for (lang in listOf("da", "sv", "nb", "de", "fr")) {
            val expected = english.toMutableMap()
            if (lang == "fr") {
                english.filterKeys { it.endsWith(".other") }.forEach { (key, args) ->
                    expected[key.removeSuffix(".other") + ".many"] = args
                }
            }
            assertEquals(lang, expected, strings("-$lang"))
        }
    }
}
