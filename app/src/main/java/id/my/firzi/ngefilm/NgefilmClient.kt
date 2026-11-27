package id.my.firzi.ngefilm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

object NgefilmClient {

    const val BASE = "https://new39.ngefilm.site/"

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun get(url: String, referer: String = BASE): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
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
        val out = ArrayList<Movie>()
        for (art in doc.select("article.item")) {
            val a = art.selectFirst("h2.entry-title a")
                ?: art.selectFirst("a[title^=Permalink ke:]")
                ?: continue
            val href = a.absUrl("href").ifEmpty { a.attr("href") }
            if (href.isEmpty()) continue
            val title = (a.attr("title").ifEmpty { a.text() })
                .replace("Permalink ke:", "").trim()
            val quality = art.selectFirst(".gmr-quality-item a")?.text() ?: ""
            val poster = art.selectFirst("img.wp-post-image")?.attr("src") ?: ""
            out.add(Movie(title, href, quality, poster.ifEmpty { null }))
        }
        return out.distinctBy { it.url }
    }

    suspend fun recommendations(limit: Int = 18): List<Movie> = withContext(Dispatchers.IO) {
        parseItems(document(BASE)).take(limit)
    }

    suspend fun search(query: String): List<Movie> = withContext(Dispatchers.IO) {
        val url = "$BASE?s=${java.net.URLEncoder.encode(query, "UTF-8")}" +
            "&searvanced&post_type=movies"
        parseItems(document(url))
    }

    suspend fun servers(movieUrl: String): List<ServerInfo> = withContext(Dispatchers.IO) {
        val doc = document(movieUrl)
        doc.select("ul.muvipro-player-tabs li a").mapNotNull { a ->
            val href = a.absUrl("href").ifEmpty { a.attr("href") }
            if (href.isEmpty()) null else ServerInfo(a.text().trim(), href)
        }
    }

    suspend fun movieDetails(movieUrl: String): Movie = withContext(Dispatchers.IO) {
        val doc = document(movieUrl)
        val title = doc.selectFirst("h1.entry-title")?.text()?.trim().orEmpty()
        val desc = doc.selectFirst("div[itemprop=description]")?.text()?.trim().orEmpty()
        val poster = doc.selectFirst("figure img.wp-post-image")?.attr("src")
            ?: doc.selectFirst("img.wp-post-image")?.attr("src") ?: ""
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
        val iframe = doc.selectFirst(".gmr-embed-responsive iframe")
            ?: doc.selectFirst("div[id^=player-] iframe")
            ?: doc.selectFirst("iframe")
        iframe?.attr("src")?.takeIf { it.isNotEmpty() }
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
                .header("User-Agent", UA)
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
        val re = Regex("""https?://[^\s"'<>]+?\.m3u8[^\s"'<>]*""")
        val found = re.findAll(unpacked).map { it.value }.toList()
        if (found.isNotEmpty()) return found.maxByOrNull { it.length }

        val fileRe = Regex("""['"]file['"]\s*[:=]\s*['"](https?://[^'"]+)['"]""")
        return fileRe.find(unpacked)?.groupValues?.get(1)
    }
}
