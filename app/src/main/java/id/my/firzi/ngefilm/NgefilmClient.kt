package id.my.firzi.ngefilm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Scraper ngefilm. Semua alamat & selector diambil dari [AppConfig] supaya
 * bisa diperbarui tanpa membangun ulang APK.
 */
object NgefilmClient {

    @Volatile
    var http: OkHttpClient = buildClient(20, 30)
        private set

    private fun buildClient(connect: Int, read: Int): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(connect.toLong(), TimeUnit.SECONDS)
            .readTimeout(read.toLong(), TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

    /** Dipanggil setiap config berubah (init / refresh). */
    fun applyConfig() {
        val c = AppConfig.current
        http = buildClient(c.connectTimeout, c.readTimeout)
    }

    val BASE: String get() = AppConfig.current.baseUrl

    private val ua: String get() = AppConfig.current.userAgent

    suspend fun get(url: String, referer: String = BASE): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Referer", referer)
            .header("Accept", "*/*")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: ""
        }
    }

    private suspend fun document(url: String, referer: String = BASE): Document {
        val html = get(url, referer)
        return Jsoup.parse(html, url)
    }

    private fun parseItems(doc: Document): List<Movie> {
        val sel = AppConfig.current.selectors
        val out = ArrayList<Movie>()
        for (art in doc.select(sel.item)) {
            val a = art.selectFirst(sel.itemLink) ?: continue
            val href = a.absUrl("href").ifEmpty { a.attr("href") }
            if (href.isEmpty()) continue
            val title = (a.attr("title").ifEmpty { a.text() })
                .replace("Permalink ke:", "").trim()
            val quality = art.selectFirst(sel.itemQuality)?.text() ?: ""
            val poster = art.selectFirst(sel.itemPoster)?.attr("src") ?: ""
            out.add(Movie(title, href, quality, poster.ifEmpty { null }))
        }
        return out.distinctBy { it.url }
    }

    suspend fun recommendations(limit: Int = -1): List<Movie> = withContext(Dispatchers.IO) {
        val max = if (limit > 0) limit else AppConfig.current.recommendationLimit
        parseItems(document(BASE)).take(max)
    }

    suspend fun search(query: String): List<Movie> = withContext(Dispatchers.IO) {
        val url = AppConfig.current.searchUrl
            .replace("{base}", BASE)
            .replace("{query}", URLEncoder.encode(query, "UTF-8"))
        parseItems(document(url))
    }

    suspend fun servers(movieUrl: String): List<ServerInfo> = withContext(Dispatchers.IO) {
        val doc = document(movieUrl)
        doc.select(AppConfig.current.selectors.tabs).mapNotNull { a ->
            val href = a.absUrl("href").ifEmpty { a.attr("href") }
            if (href.isEmpty()) null else ServerInfo(a.text().trim(), href)
        }
    }

    suspend fun movieDetails(movieUrl: String): Movie = withContext(Dispatchers.IO) {
        val sel = AppConfig.current.selectors
        val doc = document(movieUrl)
        val title = doc.selectFirst(sel.title)?.text()?.trim().orEmpty()
        val desc = doc.selectFirst(sel.description)?.text()?.trim().orEmpty()
        val poster = doc.selectFirst(sel.poster)?.attr("src") ?: ""
        val meta = StringBuilder()
        doc.selectFirst("strong:contains(Kualitas)")?.parent()?.text()?.let { meta.append(it) }
        Movie(
            title = title,
            url = movieUrl,
            quality = meta.toString().replace("Kualitas:", "").trim(),
            poster = poster.ifEmpty { null },
        ).also { detailsCache[movieUrl] = desc }
    }

    private val detailsCache = HashMap<String, String>()
    fun description(movieUrl: String): String = detailsCache[movieUrl].orEmpty()

    private suspend fun embedUrl(serverUrl: String): String? = withContext(Dispatchers.IO) {
        val doc = document(serverUrl)
        doc.selectFirst(AppConfig.current.selectors.iframe)
            ?.attr("src")
            ?.takeIf { it.isNotEmpty() }
    }

    suspend fun probe(server: ServerInfo): ProbeResult = withContext(Dispatchers.IO) {
        try {
            val embed = embedUrl(server.url) ?: return@withContext ProbeResult(
                server, error = "iframe tidak ada"
            )

            val html = get(embed, referer = BASE)

            val abyss = Abyss.extract(html)
            val options = if (abyss.isNotEmpty()) abyss else {
                val m3u8 = extractM3u8(html)
                if (m3u8 != null) listOf(StreamOption("auto", m3u8)) else emptyList()
            }

            if (options.isEmpty()) {
                return@withContext ProbeResult(server, embed = embed, error = "link tidak ditemukan")
            }

            val origin = Regex("^(https?://[^/]+/)").find(embed)?.groupValues?.get(1) ?: BASE
            val first = options.first()
            val req = Request.Builder()
                .url(first.url)
                .header("User-Agent", ua)
                .header("Referer", origin)
                .header("Range", "bytes=0-1")
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.code in 200..299) {
                    ProbeResult(
                        server = server,
                        online = true,
                        embed = embed,
                        type = if (abyss.isNotEmpty()) "mp4" else "hls",
                        options = options,
                    )
                } else {
                    ProbeResult(server, embed = embed, error = "HTTP ${resp.code}")
                }
            }
        } catch (e: Exception) {
            ProbeResult(server, error = e.message?.take(80))
        }
    }

    private fun extractM3u8(html: String): String? {
        val unpacked = Packer.unpack(html)
            .replace("\\'", "'")
            .replace("\\\"", "\"")

        // 1) playlist .m3u8 biasa
        val re = Regex("""https?://[^\s"'<>]+?\.m3u8[^\s"'<>]*""")
        val found = re.findAll(unpacked).map { it.value }.toList()
        if (found.isNotEmpty()) return found.maxByOrNull { it.length }

        // 2) situs kadang memberi URL master playlist bukan .m3u8 (mis. /master.txt)
        val alt = Regex("""https?://[^\s"'<>]+/master\.txt(?:\?[^\s"'<>]*)?""")
        alt.findAll(unpacked).map { it.value }.maxByOrNull { it.length }?.let { return it }

        // 3) format lama: {"file": "..."}
        val fileRe = Regex("""['"]file['"]\s*[:=]\s*['"](https?://[^'"]+)['"]""")
        return fileRe.find(unpacked)?.groupValues?.get(1)
    }
}
