package id.my.firzi.ngefilm

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.grid.layoutManager = GridLayoutManager(this, spanCount())
        binding.grid.adapter = adapter
        binding.grid.itemAnimator = null

        binding.searchInput.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                doSearch(binding.searchInput.text.toString())
                true
            } else false
        }

        loadRecommendations()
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
        binding.progress.visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
        if (show) binding.status.visibility = android.view.View.GONE
    }

    private fun showStatus(text: String) {
        binding.status.text = text
        binding.status.visibility = android.view.View.VISIBLE
        binding.grid.visibility = android.view.View.GONE
    }

    override fun onResume() {
        super.onResume()
        if (adapter.itemCount > 0) binding.grid.visibility = android.view.View.VISIBLE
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
            holder.binding.quality.visibility = android.view.View.VISIBLE
        } else {
            holder.binding.quality.visibility = android.view.View.GONE
        }
        holder.binding.root.setOnClickListener { onClick(m) }
    }
}
