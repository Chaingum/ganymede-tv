package app.ganymedetv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every language has every text, with the same placeholders as English. */
class TranslationsTest {
    private val res = File("src/main/res")

    /** name -> placeholders (%1$s, %2$d…) of each string and plural item. */
    private fun read(file: File): Map<String, List<String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val out = LinkedHashMap<String, List<String>>()
        val strings = doc.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val e = strings.item(i) as org.w3c.dom.Element
            if (e.getAttribute("translatable") == "false") continue
            out[e.getAttribute("name")] = placeholders(e.textContent)
        }
        val plurals = doc.getElementsByTagName("plurals")
        for (i in 0 until plurals.length) {
            val e = plurals.item(i) as org.w3c.dom.Element
            out["plurals:" + e.getAttribute("name")] = placeholders(e.getElementsByTagName("item").item(0).textContent)
        }
        return out
    }

    private fun placeholders(text: String) = Regex("%\\d+\\$[sd]").findAll(text).map { it.value }.sorted().toList()

    @Test
    fun everyLanguageIsComplete() {
        val english = read(File(res, "values/strings.xml"))
        val languages = res.listFiles { f -> f.isDirectory && Regex("values-[a-z]{2}(-r[A-Z]{2})?").matches(f.name) }!!
            .filter { File(it, "strings.xml").exists() }
        assertTrue("no translation found", languages.isNotEmpty())
        for (dir in languages) {
            val other = read(File(dir, "strings.xml"))
            assertEquals("${dir.name}: missing or extra texts", english.keys, other.keys)
            for ((name, ph) in english) assertEquals("${dir.name}/$name: placeholders", ph, other[name])
        }
    }

    @Test
    fun settingsOfferEveryTranslatedLanguage() {
        val folders = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") && File(f, "strings.xml").exists() }!!
            .map { it.name.removePrefix("values-") }
        // English is the default folder; every other one must be selectable in Settings.
        assertEquals((folders + "en").sorted(), AppLanguage.AVAILABLE.sorted())
        // …and packaged in the APK.
        val gradle = File("build.gradle.kts").readText()
        val packaged = Regex("resourceConfigurations \\+= listOf\\(([^)]*)\\)").find(gradle)!!.groupValues[1]
            .split(',').map { it.trim().trim('"') }
        assertEquals(AppLanguage.AVAILABLE.sorted(), packaged.sorted())
    }
}
