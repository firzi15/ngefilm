package id.my.firzi.ngefilm

import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Embed abyssplayer: `const datas = "base64"` berisi JSON, field `media`
 * dienkripsi AES-CTR dengan key = MD5 hex dari "user_id:slug:md5_id".
 */
object Abyss {

    private const val ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    /** Base64 decoder murni Kotlin (tanpa android.util) agar bisa diuji di JVM. */
    fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { it in ALPHABET || it == '=' }
        val out = ArrayList<Byte>(clean.length * 3 / 4 + 3)
        var buffer = 0
        var bits = 0
        for (c in clean) {
            if (c == '=') break
            val v = ALPHABET.indexOf(c)
            if (v < 0) continue
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    private val DATAS = Regex("""const datas = "([^"]+)"""")

    fun extract(html: String): List<StreamOption> {
        val m = DATAS.find(html) ?: return emptyList()
        val rawJson = try {
            String(decodeBase64(m.groupValues[1]), Charsets.ISO_8859_1)
        } catch (e: Exception) {
            return emptyList()
        }

        val root = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            return emptyList()
        }

        val slug = root.optString("slug")
        val md5Id = root.optString("md5_id")
        val userId = root.optString("user_id")
        val mediaEnc = root.optString("media")
        if (mediaEnc.isEmpty()) return emptyList()

        val digest = md5Hex("$userId:$slug:$md5Id")
        val plain = try {
            decrypt(mediaEnc, digest)
        } catch (e: Exception) {
            return emptyList()
        }

        val media = try {
            JSONObject(plain)
        } catch (e: Exception) {
            return emptyList()
        }

        val mp4 = media.optJSONObject("mp4") ?: return emptyList()
        val sources = mp4.optJSONArray("sources") ?: return emptyList()

        val firstUrls = HashMap<Int, String>()
        mp4.optJSONArray("fristDatas")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                firstUrls[o.optInt("res_id")] = o.optString("url")
            }
        }

        val out = ArrayList<StreamOption>()
        for (i in 0 until sources.length()) {
            val s = sources.optJSONObject(i) ?: continue
            var host = s.optString("url")
            if (host.isEmpty()) host = firstUrls[s.optInt("res_id")] ?: ""
            if (host.isEmpty()) continue

            val path = s.optString("path")
            val size = s.optLong("size", 0L)
            val part = s.optLong("partSize", 0L)
            out.add(
                StreamOption(
                    label = s.optString("label", "?"),
                    url = if (path.isEmpty()) host else "$host/$path",
                    size = size,
                    partial = part > 0 && size > part,
                )
            )
        }
        return out
    }

    private fun md5Hex(input: String): String {
        val d = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return d.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    private fun decrypt(enc: String, digest: String): String {
        val keyBytes = digest.toByteArray(Charsets.US_ASCII)
        val iv = keyBytes.copyOfRange(0, 16)
        val data = ByteArray(enc.length) { i -> (enc[i].code and 0xFF).toByte() }

        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            IvParameterSpec(iv)
        )
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }
}
