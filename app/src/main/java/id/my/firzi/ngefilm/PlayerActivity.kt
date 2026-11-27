package id.my.firzi.ngefilm

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import id.my.firzi.ngefilm.databinding.ActivityPlayerBinding

class PlayerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_EMBED = "embed"
        const val EXTRA_TYPE = "type"
    }

    private lateinit var binding: ActivityPlayerBinding
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val embed = intent.getStringExtra(EXTRA_EMBED).orEmpty()
        val type = intent.getStringExtra(EXTRA_TYPE).orEmpty()

        if (url.isEmpty()) {
            showError("URL kosong")
            return
        }

        play(url, embed, type)
    }

    private fun play(url: String, embed: String, type: String) {
        val referer = Regex("^(https?://[^/]+/)").find(embed)?.groupValues?.get(1)
            ?: NgefilmClient.BASE

        val httpFactory = OkHttpDataSource.Factory(NgefilmClient.http)
            .setDefaultRequestProperties(
                mapOf(
                    "User-Agent" to "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/124.0 Safari/537.36",
                    "Referer" to referer,
                    "Origin" to referer.trimEnd('/'),
                )
            )

        val isHls = type == "hls" || url.contains(".m3u8", ignoreCase = true)

        val mediaSource: MediaSource = if (isHls) {
            HlsMediaSource.Factory(httpFactory).createMediaSource(MediaItem.fromUri(url))
        } else {
            ProgressiveMediaSource.Factory(httpFactory)
                .createMediaSource(MediaItem.fromUri(url))
        }

        player = ExoPlayer.Builder(this).build().also { exo ->
            binding.playerView.player = exo
            exo.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    binding.buffering.visibility =
                        if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                }

                override fun onPlayerError(error: PlaybackException) {
                    showError("Gagal memutar: ${error.errorCodeName}\n$url")
                }
            })
            exo.setMediaSource(mediaSource)
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    private fun showError(msg: String) {
        binding.buffering.visibility = View.GONE
        binding.errorText.text = msg
        binding.errorText.visibility = View.VISIBLE
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
        binding.playerView.player = null
    }
}
