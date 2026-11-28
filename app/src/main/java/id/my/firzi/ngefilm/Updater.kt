package id.my.firzi.ngefilm

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String = "",
)

/**
 * Auto-update: membandingkan versi terpasang dengan `version.json` di repo,
 * mengunduh APK baru, lalu membuka dialog pemasangan Android.
 * Tidak perlu adb / flashdisk / reinstall manual.
 */
object Updater {

    private const val PREFS = "ngefilm_update"
    private const val KEY_SKIP = "skip_version"

    fun installedCode(ctx: Context): Int = try {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    } catch (e: PackageManager.NameNotFoundException) {
        BuildConfig.VERSION_CODE
    }

    fun skippedVersion(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SKIP, 0)

    fun skip(ctx: Context, code: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_SKIP, code).apply()
    }

    /** null = tidak ada update / gagal / dimatikan lewat config. */
    suspend fun check(ctx: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        val cfg = AppConfig.current.update
        if (!cfg.enabled) return@withContext null

        val body = try {
            val req = Request.Builder().url(cfg.manifestUrl)
                .header("User-Agent", "ngefilm-updater")
                .header("Cache-Control", "no-cache")
                .build()
            NgefilmClient.http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                r.body?.string() ?: return@withContext null
            }
        } catch (e: Exception) {
            return@withContext null
        }

        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        val code = json.optInt("versionCode", 0)
        val url = json.optString("apk", "")
        if (code <= installedCode(ctx) || url.isEmpty()) return@withContext null
        if (code <= skippedVersion(ctx)) return@withContext null

        UpdateInfo(
            versionCode = code,
            versionName = json.optString("versionName", code.toString()),
            apkUrl = url,
            notes = json.optString("notes", ""),
        )
    }

    suspend fun download(
        ctx: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(info.apkUrl)
            .header("User-Agent", "ngefilm-updater")
            .build()
        val target = File(ctx.cacheDir, "update.apk")
        NgefilmClient.http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("unduh gagal: HTTP ${resp.code}")
            val total = resp.body?.contentLength() ?: -1L
            val body = resp.body ?: error("kosong")
            target.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    var sent = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        sent += n
                        if (total > 0) {
                            val pct = (sent * 100 / total).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
        }
        target
    }

    fun installIntent(ctx: Context, apk: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            ctx, "${ctx.packageName}.updates", apk
        )
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
