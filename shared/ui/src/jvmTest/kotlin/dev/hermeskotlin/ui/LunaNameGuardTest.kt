package dev.hermeskotlin.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

/**
 * The app is called Luna. No string resource, in any of the app's catalogues and languages, may still call it by
 * its old names ([OLD_NAMES]), and every launcher label (`app_name`) is Luna.
 *
 * Allowed, because it isn't the app's name: what the push plugin is called on the gateway. The credit line on About
 * (`luna_credit_based_on`) names whose work Luna contains in every language, as the MIT licence asks. Comments
 * (translator notes, which may quote class names) aren't read here.
 * The old names are built from their bytes, so this file doesn't name them (LunaRebrandGuardTest).
 */
class LunaNameGuardTest {
    private val repo = File("../..").canonicalFile

    private val older = OLD_NAMES[1].lowercase()

    private val oldName = Regex(OLD_NAMES.joinToString("|"), RegexOption.IGNORE_CASE)

    /** The one identifier kept on purpose (see the class doc); everything else naming the old app fails. */
    private val identifiers = listOf("$older-push")

    private val creditKey = "luna_credit_based_on"

    private fun catalogues(): List<File> {
        val roots = listOf(
            File(repo, "shared/ui/src/commonMain/composeResources"),
            File(repo, "desktopApp/src/jvmMain/composeResources"),
        ) + listOf("androidApp", "wearApp").flatMap { app ->
            File(repo, "$app/src").listFiles { f -> f.isDirectory }.orEmpty().map { File(it, "res") }
        }
        return roots.filter { it.isDirectory }.flatMap { root ->
            root.listFiles { f -> f.isDirectory && (f.name == "values" || f.name.startsWith("values-")) }.orEmpty().flatMap { dir ->
                dir.listFiles { f -> f.extension == "xml" }.orEmpty().toList()
            }
        }
    }

    /** Each translatable text in [file] (strings, plurals' items, arrays' items) by its name, plus `app_name`. */
    private fun texts(file: File): List<Pair<String, String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val out = mutableListOf<Pair<String, String>>()
        for (tag in listOf("string", "plurals", "string-array")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val e = nodes.item(i) as Element
                val name = e.getAttribute("name")
                if (e.getAttribute("translatable") == "false" && name != "app_name") continue
                out += name to e.textContent
            }
        }
        return out
    }

    @Test
    fun noStringCallsTheAppByItsOldName() {
        val files = catalogues()
        assertTrue(files.size > 300, "Found only ${files.size} string files under ${repo.path}")
        val problems = mutableListOf<String>()
        var credits = 0
        files.forEach { file ->
            texts(file).forEach { (name, text) ->
                if (name == creditKey) {
                    credits++
                    if ("Giton22" !in text || "MIT" !in text) problems += "${file.parentFile.name}/${file.name}: $name should name the author and the licence"
                }
                val rest = identifiers.fold(text) { acc, id -> acc.replace(id, "") }
                if (oldName.containsMatchIn(rest)) problems += "${file.parentFile.name}/${file.name}: $name: $text"
            }
        }
        assertEquals(7, credits, "The credit line should be in all 7 languages")
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun everyLauncherLabelIsLuna() {
        fun appName(path: String): String? = texts(File(repo, path)).firstOrNull { it.first == "app_name" }?.second
        assertEquals("Luna", appName("androidApp/src/main/res/values/strings.xml"))
        assertEquals("Luna Dev", appName("androidApp/src/dev/res/values/strings.xml"))
        assertEquals("Luna", appName("wearApp/src/main/res/values/strings.xml"))
    }
}

/** The app's names before Luna: the one it had, then its older upstream name. */
internal val OLD_NAMES = listOf(
    String(byteArrayOf(75, 121, 108, 108, 101, 110, 101)),
    String(byteArrayOf(72, 101, 114, 97, 108, 100)),
)
