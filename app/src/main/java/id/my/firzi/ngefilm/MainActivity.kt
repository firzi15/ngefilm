package id.my.firzi.ngefilm

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import id.my.firzi.ngefilm.databinding.ActivityMainBinding
import id.my.firzi.ngefilm.databinding.ItemMovieBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val adapter = MovieAdapter { movie -> openDetail(movie) }
    private var updateShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        AppConfig.init(this)

        binding.grid.layoutManager = GridLayoutManager(this, spanCount())
        binding.grid.adapter = adapter
        binding.grid.itemAnimator = null

        binding.searchInput.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                doSearch(binding.searchInput.text.toString())
                true
            } else false
        }

        // Tekan lama label kanan (atau tombol MENU) = ambil ulang config dari GitHub.
        binding.sectionLabel.setOnLongClickListener { refreshConfig(true); true }
        binding.sectionLabel.isFocusable = true

        start()
    }

    private fun start() {
        showLoading(true)
        lifecycleScope.launch {
            runCatching { AppConfig.refresh(this@MainActivity) }
            showNotice()
            loadRecommendations()
            checkUpdate()
        }
    }

    private fun showNotice() {
        val notice = AppConfig.current.notice.trim()
        binding.notice.text = notice
        binding.notice.visibility = if (notice.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun refreshConfig(manual: Boolean) {
        if (manual) Toast.makeText(this, "Menyegarkan konfigurasi...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val changed = runCatching { AppConfig.refresh(this@MainActivity) }.getOrDefault(false)
            showNotice()
            if (manual) {
                val msg = when {
                    AppConfig.lastError != null -> "Gagal ambil config: ${AppConfig.lastError}"
                    changed -> "Config diperbarui (v${AppConfig.current.version})"
                    else -> "Config sudah terbaru (v${AppConfig.current.version})"
                }
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
            }
            if (changed) loadRecommendations()
        }
    }

    private fun checkUpdate() {
        if (updateShown) return
        lifecycleScope.launch {
            val info = runCatching { Updater.check(this@MainActivity) }.getOrNull() ?: return@launch
            updateShown = true
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Update tersedia: v${info.versionName}")
                .setMessage(
                    (info.notes.ifEmpty { "Versi baru sudah siap dipasang." }) +
                        "\n\nTidak perlu cabut APK manual - langsung dipasang dari aplikasi."
                )
                .setPositiveButton("Pasang") { _, _ -> installUpdate(info) }
                .setNeutralButton("Nanti") { _, _ -> }
                .setNegativeButton("Lewati versi ini") { _, _ ->
                    Updater.skip(this@MainActivity, info.versionCode)
                }
                .show()
        }
    }

    private fun installUpdate(info: UpdateInfo) {
        val toast = Toast.makeText(this, "Mengunduh update...", Toast.LENGTH_LONG)
        toast.show()
        lifecycleScope.launch {
            runCatching { Updater.download(this@MainActivity, info) }
                .onSuccess { apk ->
                    Toast.makeText(this@MainActivity, "Membuka pemasang...", Toast.LENGTH_SHORT)
                        .show()
                    runCatching { startActivity(Updater.installIntent(this@MainActivity, apk)) }
                        .onFailure {
                            Toast.makeText(
                                this@MainActivity,
                                "Izinkan 'Instal aplikasi tidak dikenal' untuk Ngefilm",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
                .onFailure {
                    Toast.makeText(
                        this@MainActivity,
                        "Gagal unduh update: ${it.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    private fun spanCount(): Int {
        val widthDp = resources.configuration.screenWidthDp
        return (widthDp / 160).coerceIn(3, 8)
    }

    private fun loadRecommendations() {
        showLoading(true)
        binding.sectionLabel.setText(R.string.recommendation)
        lifecycleScope.launch {
            runCatching { NgefilmClient.recommendations() }
                .onSuccess { list ->
                    showLoading(false)
                    if (list.isEmpty()) showStatus(getString(R.string.no_result))
                    else adapter.submit(list)
                }
                .onFailure {
                    showLoading(false)
                    showStatus("Gagal memuat: ${it.message}")
                }
        }
    }

    private fun doSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            loadRecommendations()
            return
        }
        showLoading(true)
        binding.sectionLabel.text = getString(R.string.results)
        lifecycleScope.launch {
            runCatching { NgefilmClient.search(q) }
                .onSuccess { list ->
                    showLoading(false)
                    if (list.isEmpty()) showStatus(getString(R.string.no_result))
                    else adapter.submit(list)
                }
                .onFailure {
                    showLoading(false)
                    showStatus("Gagal mencari: ${it.message}")
                }
        }
    }

    private fun openDetail(movie: Movie) {
        startActivity(
            Intent(this, DetailActivity::class.java)
                .putExtra(DetailActivity.EXTRA_TITLE, movie.title)
                .putExtra(DetailActivity.EXTRA_URL, movie.url)
                .putExtra(DetailActivity.EXTRA_POSTER, movie.poster)
                .putExtra(DetailActivity.EXTRA_QUALITY, movie.quality)
        )
    }

    private fun showLoading(show: Boolean) {
        binding.progress.visibility = if (show) View.VISIBLE else View.GONE
        if (show) binding.status.visibility = View.GONE
    }

    private fun showStatus(text: String) {
        binding.status.text = text
        binding.status.visibility = View.VISIBLE
        binding.grid.visibility = View.GONE
    }

    override fun onResume() {
        super.onResume()
        if (adapter.itemCount > 0) binding.grid.visibility = View.VISIBLE
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            refreshConfig(true)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

class MovieAdapter(
    private val onClick: (Movie) -> Unit,
) : RecyclerView.Adapter<MovieAdapter.Holder>() {

    private val items = ArrayList<Movie>()

    fun submit(list: List<Movie>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    class Holder(val binding: ItemMovieBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val b = ItemMovieBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(b)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val m = items[position]
        holder.binding.title.text = m.title
        holder.binding.poster.load(m.poster) {
            crossfade(true)
            placeholder(android.graphics.drawable.ColorDrawable(0xFF1A1D24.toInt()))
            error(android.graphics.drawable.ColorDrawable(0xFF1A1D24.toInt()))
        }
        if (m.quality.isNotEmpty()) {
            holder.binding.quality.text = m.quality
            holder.binding.quality.visibility = View.VISIBLE
        } else {
            holder.binding.quality.visibility = View.GONE
        }
        holder.binding.root.setOnClickListener { onClick(m) }
    }
}
