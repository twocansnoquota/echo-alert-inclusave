package com.inclusave.echoalert

import android.content.Context
import android.content.res.Configuration
import android.util.Xml
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class TerritoryProfile(
    val countryCode: String,
    val flag: String,
    val name: String,
    val region: String,
    val defaultLang: String,
    val signLangCode: String,
    val signLangName: String,
    val emergencyRelay: String
)

/**
 * Global Internationalization (i18n) & XML Language Pack Manager for Inclusave.
 * - Supports 32+ exportable countries/territories with flags, local Sign Language paradigms,
 *   and emergency relay numbers.
 * - Uses standard Android XML <resources><string name="...">...</string></resources> packs
 *   for both bundled locales (en, es, fr, pt) and runtime drop-in custom XML language packs.
 */
object LanguagePackManager {
    private const val PREFS = "inclusave_i18n_prefs"
    private const val KEY_TERRITORY = "territory_code"
    private const val KEY_LANG = "lang_code"
    private const val KEY_CUSTOM_PACK_NAME = "custom_pack_name"
    private const val CUSTOM_XML_FILE = "custom_language_pack.xml"

    val territories: List<TerritoryProfile> = listOf(
        // Caribbean
        TerritoryProfile("TT", "🇹🇹", "Trinidad & Tobago", "Caribbean", "en", "TTSL", "Trinidad & Tobago Sign Language", "999"),
        TerritoryProfile("JM", "🇯🇲", "Jamaica", "Caribbean", "en", "JSL", "Jamaican Sign Language", "119"),
        TerritoryProfile("BB", "🇧🇧", "Barbados", "Caribbean", "en", "BSL/ASL", "Barbados Sign Language", "211"),
        TerritoryProfile("GY", "🇬🇾", "Guyana", "Caribbean", "en", "ASL", "Guyana Sign Language", "911"),
        TerritoryProfile("BS", "🇧🇸", "Bahamas", "Caribbean", "en", "ASL", "Bahamas Sign Language", "919"),
        TerritoryProfile("LC", "🇱🇨", "Saint Lucia", "Caribbean", "en", "SLSL", "Saint Lucian Sign Language", "999"),
        TerritoryProfile("GD", "🇬🇩", "Grenada", "Caribbean", "en", "ASL", "Grenada Sign Language", "911"),
        TerritoryProfile("VC", "🇻🇨", "St. Vincent & Grenadines", "Caribbean", "en", "ASL", "SVG Sign Language", "999"),
        TerritoryProfile("AG", "🇦🇬", "Antigua & Barbuda", "Caribbean", "en", "ASL", "Antigua Sign Language", "911"),
        TerritoryProfile("DM", "🇩🇲", "Dominica", "Caribbean", "en", "ASL", "Dominica Sign Language", "999"),
        TerritoryProfile("KN", "🇰🇳", "St. Kitts & Nevis", "Caribbean", "en", "ASL", "SKN Sign Language", "911"),
        TerritoryProfile("BZ", "🇧🇿", "Belize", "Caribbean", "en", "ASL", "Belize Sign Language", "911"),
        TerritoryProfile("HT", "🇭🇹", "Haiti", "Caribbean", "fr", "LSH", "Langue des Signes Haïtienne", "114"),
        TerritoryProfile("DO", "🇩🇴", "Dominican Republic", "Caribbean", "es", "LSRD", "Lengua de Señas Dominicana", "911"),
        TerritoryProfile("CU", "🇨🇺", "Cuba", "Caribbean", "es", "LSC", "Lengua de Señas Cubana", "106"),
        TerritoryProfile("PR", "🇵🇷", "Puerto Rico", "Caribbean", "es", "PRSL", "Puerto Rican Sign Language", "911"),
        TerritoryProfile("SR", "🇸🇷", "Suriname", "Caribbean", "nl", "NGT", "Suriname Sign Language", "115"),
        // Americas
        TerritoryProfile("US", "🇺🇸", "United States", "Americas", "en", "ASL", "American Sign Language", "911"),
        TerritoryProfile("CA", "🇨🇦", "Canada", "Americas", "en", "ASL/LSQ", "ASL & Langue des Signes Québécoise", "911"),
        TerritoryProfile("MX", "🇲🇽", "Mexico", "Americas", "es", "LSM", "Lengua de Señas Mexicana", "911"),
        TerritoryProfile("BR", "🇧🇷", "Brazil", "Americas", "pt", "LIBRAS", "Língua Brasileira de Sinais", "190"),
        TerritoryProfile("CO", "🇨🇴", "Colombia", "Americas", "es", "LSC", "Lengua de Señas Colombiana", "123"),
        TerritoryProfile("VE", "🇻🇪", "Venezuela", "Americas", "es", "LSV", "Lengua de Señas Venezolana", "911"),
        // Europe
        TerritoryProfile("GB", "🇬🇧", "United Kingdom", "Europe", "en", "BSL", "British Sign Language", "999"),
        TerritoryProfile("ES", "🇪🇸", "Spain", "Europe", "es", "LSE", "Lengua de Signos Española", "112"),
        TerritoryProfile("FR", "🇫🇷", "France", "Europe", "fr", "LSF", "Langue des Signes Française", "114"),
        TerritoryProfile("NL", "🇳🇱", "Netherlands", "Europe", "nl", "NGT", "Nederlandse Gebarentaal", "112"),
        TerritoryProfile("DE", "🇩🇪", "Germany", "Europe", "de", "DGS", "Deutsche Gebärdensprache", "112"),
        // Africa & Asia-Pacific
        TerritoryProfile("NG", "🇳🇬", "Nigeria", "Africa", "en", "NSL", "Nigerian Sign Language", "112"),
        TerritoryProfile("KE", "🇰🇪", "Kenya", "Africa", "en", "KSL", "Kenyan Sign Language", "999"),
        TerritoryProfile("ZA", "🇿🇦", "South Africa", "Africa", "en", "SASL", "South African Sign Language", "112"),
        TerritoryProfile("IN", "🇮🇳", "India", "Asia-Pacific", "en", "ISL", "Indian Sign Language", "112"),
        TerritoryProfile("AU", "🇦🇺", "Australia", "Asia-Pacific", "en", "Auslan", "Australian Sign Language", "000"),
        TerritoryProfile("JP", "🇯🇵", "Japan", "Asia-Pacific", "ja", "JSL", "Japanese Sign Language", "110")
    )

    val bundledLanguages = listOf(
        "en" to "English (EN)",
        "es" to "Español (ES)",
        "fr" to "Français (FR)",
        "pt" to "Português (PT)"
    )

    var activeTerritoryCode by mutableStateOf("TT")
        private set
    var activeLangCode by mutableStateOf("en")
        private set
    var customPackName by mutableStateOf<String?>(null)
        private set
    var customStrings by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    fun init(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        activeTerritoryCode = prefs.getString(KEY_TERRITORY, "TT") ?: "TT"
        activeLangCode = prefs.getString(KEY_LANG, "en") ?: "en"
        customPackName = prefs.getString(KEY_CUSTOM_PACK_NAME, null)
        val file = File(File(ctx.filesDir, "language_packs"), CUSTOM_XML_FILE)
        if (file.exists()) {
            customStrings = parseAndroidStringsXml(file.readText())
        }
    }

    fun activeTerritory(): TerritoryProfile {
        return territories.firstOrNull { it.countryCode == activeTerritoryCode } ?: territories.first()
    }

    fun setTerritory(ctx: Context, code: String) {
        val profile = territories.firstOrNull { it.countryCode == code } ?: return
        activeTerritoryCode = profile.countryCode
        val supported = bundledLanguages.map { it.first }
        if (profile.defaultLang in supported) {
            activeLangCode = profile.defaultLang
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TERRITORY, activeTerritoryCode)
            .putString(KEY_LANG, activeLangCode)
            .apply()
    }

    fun setLanguage(ctx: Context, langCode: String) {
        activeLangCode = langCode.lowercase()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LANG, activeLangCode)
            .apply()
    }

    /** Parses standard Android <resources><string name="key">value</string></resources> XML. */
    fun parseAndroidStringsXml(xmlContent: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        return try {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xmlContent))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "string") {
                    val key = parser.getAttributeValue(null, "name")
                    val text = parser.nextText()
                    if (!key.isNullOrBlank()) {
                        out[key.trim()] = text
                            .replace("\\'", "'")
                            .replace("\\\"", "\"")
                            .replace("\\n", "\n")
                    }
                }
                event = parser.next()
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /** Downloads, validates, and activates an external XML language pack at runtime. */
    fun importXmlPackFromUrl(ctx: Context, url: String): Result<Int> {
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Enter a valid http(s) XML URL"))
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(clean).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 15_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) {
                return Result.failure(IllegalStateException("HTTP ${conn.responseCode}"))
            }
            val xml = conn.inputStream.bufferedReader().use { it.readText() }
            val parsed = parseAndroidStringsXml(xml)
            if (parsed.isEmpty()) {
                return Result.failure(IllegalArgumentException("No <string name=\"...\"> entries found in XML"))
            }
            val dir = File(ctx.filesDir, "language_packs").apply { mkdirs() }
            File(dir, CUSTOM_XML_FILE).writeText(xml)
            val packLabel = clean.substringAfterLast('/').ifBlank { "custom_pack.xml" }
            customStrings = parsed
            customPackName = packLabel
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_CUSTOM_PACK_NAME, packLabel)
                .apply()
            Result.success(parsed.size)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    fun clearCustomPack(ctx: Context) {
        File(File(ctx.filesDir, "language_packs"), CUSTOM_XML_FILE).delete()
        customStrings = emptyMap()
        customPackName = null
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_CUSTOM_PACK_NAME)
            .apply()
    }

    /** Exports an XML template file into filesDir/language_packs/ for community translators. */
    fun exportTemplateXml(ctx: Context): File {
        val dir = File(ctx.filesDir, "language_packs").apply { mkdirs() }
        val out = File(dir, "inclusave_language_pack_template.xml")
        val keys = listOf(
            "app_name" to "Inclusave",
            "nav_home" to "Home",
            "nav_alerts" to "Alerts",
            "nav_learn" to "Learn",
            "nav_saved" to "Saved",
            "nav_settings" to "Settings",
            "player_subject_feed" to "Subject Feed",
            "player_interpreter_feed" to "%1\$s Interpreter",
            "comments_record_cta" to "Record %1\$s Video Comment",
            "alert_active_emergency" to "ACTIVE EMERGENCY",
            "alert_relay_cta" to "Text %1\$s Emergency Relay",
            "campaign_build_together" to "Build %1\$s Together"
        )
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        sb.append("<!-- Inclusave XML Language Pack Template -->\n")
        sb.append("<resources>\n")
        keys.forEach { (k, v) ->
            sb.append("    <string name=\"$k\">$v</string>\n")
        }
        sb.append("</resources>\n")
        out.writeText(sb.toString())
        return out
    }

    /**
     * Resolves a localized string by XML key:
     * 1. Runtime imported XML language pack (if active)
     * 2. Bundled Android res/values-<lang>/strings.xml
     * 3. Default English fallback
     */
    fun t(ctx: Context, key: String, fallback: String, vararg args: Any): String {
        val raw = customStrings[key] ?: run {
            try {
                val resId = ctx.resources.getIdentifier(key, "string", ctx.packageName)
                if (resId != 0) {
                    val conf = Configuration(ctx.resources.configuration)
                    conf.setLocale(Locale(activeLangCode))
                    ctx.createConfigurationContext(conf).resources.getString(resId)
                } else fallback
            } catch (_: Exception) {
                fallback
            }
        }
        return if (args.isEmpty()) raw else try {
            String.format(Locale.getDefault(), raw, *args)
        } catch (_: Exception) {
            raw
        }
    }
}

@Composable
fun TerritoryAndLanguagePackCard(ctx: Context) {
    LaunchedEffect(Unit) { LanguagePackManager.init(ctx) }
    val scope = rememberCoroutineScope()
    val active = LanguagePackManager.activeTerritory()
    var search by remember { mutableStateOf("") }
    var xmlUrl by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val filteredTerritories = remember(search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) LanguagePackManager.territories
        else LanguagePackManager.territories.filter {
            it.name.lowercase().contains(q) ||
                it.countryCode.lowercase().contains(q) ||
                it.signLangCode.lowercase().contains(q) ||
                it.region.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0F0F0F))
            .border(1.dp, Color(0xFF262626), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            LanguagePackManager.t(ctx, "i18n_section_title", "Territory, Flag & Language Pack"),
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            LanguagePackManager.t(ctx, "i18n_section_desc", "Adapt Inclusave for any country, flag, spoken language, and Sign Language paradigm."),
            color = Color(0xFFA1A1AA),
            fontSize = 11.sp
        )

        // Active Territory Summary Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF18181B))
                .border(0.8.dp, Color(0xFF3F3F46), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("${active.flag}  ${active.name} (${active.countryCode})", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("${active.signLangCode} · ${active.signLangName} · Relay ${active.emergencyRelay}", color = Color(0xFF6EE7B7), fontSize = 10.sp)
            }
            Text(
                LanguagePackManager.activeLangCode.uppercase(),
                color = Color(0xFF7DD3FC),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF0C4A6E)).padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        // Country / Flag Filter & Scrollable Picker (34 Territories)
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search country, region, or sign language (e.g. Jamaica, BSL, LSM)...", color = Color(0xFF71717A), fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF10B981),
                unfocusedBorderColor = Color(0xFF2E2E2E)
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filteredTerritories.forEach { t ->
                val sel = t.countryCode == active.countryCode
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) Color(0xFF1E293B) else Color(0xFF18181B))
                        .border(1.dp, if (sel) Color(0xFF10B981) else Color(0xFF27272A), RoundedCornerShape(8.dp))
                        .clickable {
                            LanguagePackManager.setTerritory(ctx, t.countryCode)
                            statusMsg = "Switched to ${t.flag} ${t.name} (${t.signLangCode}, Relay ${t.emergencyRelay})"
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(t.flag, fontSize = 14.sp)
                    Text("${t.countryCode} · ${t.signLangCode}", color = if (sel) Color.White else Color(0xFFD4D4D8), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Bundled XML Language Pack Switcher
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("XML Pack:", color = Color(0xFFA1A1AA), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            LanguagePackManager.bundledLanguages.forEach { (code, label) ->
                val sel = LanguagePackManager.activeLangCode == code && LanguagePackManager.customPackName == null
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) Color(0xFF10B981) else Color(0xFF18181B))
                        .border(0.8.dp, if (sel) Color(0xFF34D399) else Color(0xFF2E2E2E), RoundedCornerShape(6.dp))
                        .clickable {
                            LanguagePackManager.clearCustomPack(ctx)
                            LanguagePackManager.setLanguage(ctx, code)
                            statusMsg = "Loaded bundled XML pack: $label"
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(label, color = if (sel) Color(0xFF042F2E) else Color(0xFFE4E4E7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Runtime Drop-In Custom XML Language Pack Loader
        OutlinedTextField(
            value = xmlUrl,
            onValueChange = { xmlUrl = it },
            placeholder = { Text("https://.../inclusave_pack_<locale>.xml", color = Color(0xFF71717A), fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF38BDF8),
                unfocusedBorderColor = Color(0xFF2E2E2E)
            )
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0C4A6E))
                    .clickable {
                        scope.launch {
                            statusMsg = "Fetching XML pack..."
                            val res = withContext(Dispatchers.IO) { LanguagePackManager.importXmlPackFromUrl(ctx, xmlUrl) }
                            statusMsg = res.fold(
                                onSuccess = { n -> "Loaded custom XML pack ($n strings active)" },
                                onFailure = { e -> "Import failed: ${e.message}" }
                            )
                        }
                    }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Load XML URL", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF27272A))
                    .clickable {
                        val f = LanguagePackManager.exportTemplateXml(ctx)
                        statusMsg = "Template exported: ${f.name}"
                    }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Export XML Template", color = Color(0xFFE4E4E7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (LanguagePackManager.customPackName != null) {
            Text(
                "Active Custom XML: ${LanguagePackManager.customPackName} (${LanguagePackManager.customStrings.size} strings)",
                color = Color(0xFF38BDF8),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (!statusMsg.isNullOrBlank()) {
            Text(statusMsg!!, color = Color(0xFFFDE047), fontSize = 10.sp)
        }
    }
}
