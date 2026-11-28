package id.my.firzi.ngefilm

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Konfigurasi aplikasi yang bisa diubah tanpa membangun ulang APK.
 *
 * Sumber (urut prioritas):
 *  1. `config/ngefilm.json` di repo GitHub (diambil tiap app dibuka)
 *  2. cache hasil unduhan sebelumnya (SharedPreferences)
 *  3. `assets/ngefilm.json` yang dibawa APK
 *
 * Artinya: kalau situs ganti domain / ubah struktur HTML, cukup edit
 * `config/ngefilm.json` di GitHub lalu buka ulang aplikasi. Tanpa reinstall.
 */
object AppConfig {

    const val REMOTE_URL =
        "https://raw.githubusercontent.com/firzi15/ngefilm/main/config/ngefilm.json"

    private const val PREFS = "ngefilm_config"
    private const val KEY_JSON = "json"

    @Volatile
    var current: Config = Config()
        private set

    @Volatile
    var lastError: String? = null
        private set

    @Volatile
    var fromRemote: Boolean = false
        private set

    fun init(ctx: Context) {
        val cached = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null)
        val raw = cached ?: runCatching {
            ctx.assets.open("ngefilm.json").bufferedReader().use { it.readText() }
        }.getOrNull()

        current = raw?.let { runCatching { Config.parse(it) }.getOrNull() } ?: Config()
        fromRemote = cached != null
        NgefilmClient.applyConfig()
    }

    /** Ambil config terbaru dari GitHub. Mengembalikan true bila isinya berubah. */
    suspend fun refresh(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val fetched = try {
            NgefilmClient.get(REMOTE_URL, referer = REMOTE_URL)
        } catch (e: Exception) {
            lastError = e.message?.take(120)
            return@withContext false
        }

        val parsed = runCatching { Config.parse(fetched) }.getOrElse {
            lastError = "config tidak valid: ${it.message?.take(80)}"
            return@withContext false
        }

        val changed = parsed != current
        current = parsed
        fromRemote = true
        lastError = null
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_JSON, fetched).apply()
        NgefilmClient.applyConfig()
        changed
    }

    /** Hapus cache, kembali ke config bawaan APK. */
    fun resetCache(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        init(ctx)
    }
}

data class Selectors(
    val item: String = "article.item",
    val itemLink: String = "h2.entry-title a, a[title^=Permalink ke:]",
    val itemQuality: String = ".gmr-quality-item a",
    val itemPoster: String = "img.wp-post-image",
    val tabs: String = "ul.muvipro-player-tabs li a",
    val title: String = "h1.entry-title",
    val description: String = "div[itemprop=description]",
    val poster: String = "figure img.wp-post-image, img.wp-post-image",
    val iframe: String = ".gmr-embed-responsive iframe, div[id^=player-] iframe, iframe",
)

data class PlayerConfig(
    val userAgent: String =
        "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0 Safari/537.36",
    val headers: Map<String, String> = emptyMap(),
)

data class UpdateConfig(
    val enabled: Boolean = true,
    val manifestUrl: String =
        "https://raw.githubusercontent.com/firzi15/ngefilm/main/version.json",
)

data class Config(
    val version: Int = 1,
    val baseUrl: String = "https://new39.ngefilm.site/",
    val userAgent: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0 Safari/537.36",
    val connectTimeout: Int = 20,
    val readTimeout: Int = 30,
    val searchUrl: String = "{base}?s={query}&search=advanced&post_type=movies",
    val recommendationLimit: Int = 18,
    val selectors: Selectors = Selectors(),
    val player: PlayerConfig = PlayerConfig(),
    val update: UpdateConfig = UpdateConfig(),
    val notice: String = "",
) {
    companion object {
        fun parse(raw: String): Config {
            val root = JSONObject(raw)
            val d = Config()

            val s = root.optJSONObject("selectors") ?: JSONObject()
            val selectors = Selectors(
                item = s.optString("item", d.selectors.item),
                itemLink = s.optString("itemLink", d.selectors.itemLink),
                itemQuality = s.optString("itemQuality", d.selectors.itemQuality),
                itemPoster = s.optString("itemPoster", d.selectors.itemPoster),
                tabs = s.optString("tabs", d.selectors.tabs),
                title = s.optString("title", d.selectors.title),
                description = s.optString("description", d.selectors.description),
                poster = s.optString("poster", d.selectors.poster),
                iframe = s.optString("iframe", d.selectors.iframe),
            )

            val p = root.optJSONObject("player") ?: JSONObject()
            val headers = LinkedHashMap<String, String>()
            p.optJSONObject("headers")?.let { h ->
                for (k in h.keys()) headers[k] = h.optString(k)
            }
            val player = PlayerConfig(
                userAgent = p.optString("userAgent", d.player.userAgent),
                headers = headers,
            )

            val u = root.optJSONObject("update") ?: JSONObject()
            val update = UpdateConfig(
                enabled = u.optBoolean("enabled", d.update.enabled),
                manifestUrl = u.optString("manifestUrl", d.update.manifestUrl),
            )

            return Config(
                version = root.optInt("version", d.version),
                baseUrl = root.optString("baseUrl", d.baseUrl).let {
                    if (it.endsWith("/")) it else "$it/"
                },
                userAgent = root.optString("userAgent", d.userAgent),
                connectTimeout = root.optInt("connectTimeout", d.connectTimeout).coerceIn(5, 120),
                readTimeout = root.optInt("readTimeout", d.readTimeout).coerceIn(5, 180),
                searchUrl = root.optString("searchUrl", d.searchUrl),
                recommendationLimit = root.optInt("recommendationLimit", d.recommendationLimit)
                    .coerceIn(6, 60),
                selectors = selectors,
                player = player,
                update = update,
                notice = root.optString("notice", d.notice),
            )
        }
    }
}
