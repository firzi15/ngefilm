package id.my.firzi.ngefilm

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import id.my.firzi.ngefilm.databinding.ActivityDetailBinding
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

class DetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_URL = "url"
        const val EXTRA_POSTER = "poster"
        const val EXTRA_QUALITY = "quality"
    }

    private lateinit var binding: ActivityDetailBinding
    private lateinit var movieUrl: String
    private lateinit var movieTitle: String

    private val probes = ArrayList<ProbeResult>()
    private var selected: ProbeResult? = null

    private val serverAdapter = ChipAdapter { index ->
        val p = probes.getOrNull(index)
        if (p != null && p.online) {
            selected = p
            showQualities(p)
        }
    }

    private val qualityAdapter = ChipAdapter { index ->
        val p = selected
        val opt = p?.options?.getOrNull(index)
        if (p != null && opt != null) {
            startActivity(
                Intent(this, PlayerActivity::class.java)
                    .putExtra(PlayerActivity.EXTRA_URL, opt.url)
                    .putExtra(PlayerActivity.EXTRA_TITLE, movieTitle)
                    .putExtra(PlayerActivity.EXTRA_EMBED, p.embed)
                    .putExtra(PlayerActivity.EXTRA_TYPE, p.type)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        movieTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        movieUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        val poster = intent.getStringExtra(EXTRA_POSTER)
        val quality = intent.getStringExtra(EXTRA_QUALITY).orEmpty()

        binding.title.text = movieTitle
        binding.meta.text = quality
        binding.poster.load(poster) {
            crossfade(true)
            placeholder(android.graphics.drawable.ColorDrawable(0xFF1A1D24.toInt()))
        }

        binding.servers.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.servers.adapter = serverAdapter

        binding.qualities.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.qualities.adapter = qualityAdapter

        load()
    }

    private fun load() {
        binding.progress.visibility = View.VISIBLE
        binding.serverStatus.text = getString(R.string.checking)

        lifecycleScope.launch {
            // detail sinopsis
            launch {
                runCatching { NgefilmClient.movieDetails(movieUrl) }
                    .onSuccess {
                        binding.description.text = NgefilmClient.description(movieUrl)
                        if (binding.meta.text.isNullOrEmpty() && it.quality.isNotEmpty()) {
                            binding.meta.text = it.quality
                        }
                    }
            }

            val servers = runCatching { NgefilmClient.servers(movieUrl) }
                .getOrElse { emptyList() }

            if (servers.isEmpty()) {
                binding.progress.visibility = View.GONE
                binding.serverStatus.text = "Tidak ada server streaming."
                return@launch
            }

            val results = servers.map { srv -> async { NgefilmClient.probe(srv) } }.awaitAll()

            binding.progress.visibility = View.GONE
            probes.clear()
            probes.addAll(results)
            serverAdapter.submit(probes.map { p ->
                val tag = if (p.online) getString(R.string.online) else getString(R.string.offline)
                "${p.server.name}  [$tag]"
            })

            val onlineCount = results.count { it.online }
            binding.serverStatus.text =
                "$onlineCount dari ${results.size} server online"

            results.firstOrNull { it.online }?.let { first ->
                selected = first
                showQualities(first)
                binding.servers.post {
                    binding.servers.findViewHolderForAdapterPosition(results.indexOf(first))
                        ?.itemView?.requestFocus()
                }
            }
        }
    }

    private fun showQualities(probe: ProbeResult) {
        qualityAdapter.submit(probe.options.map { o ->
            if (o.size > 0) "${o.label}  ${o.size / 1048576} MB" else o.label
        })
        binding.qualities.visibility = View.VISIBLE
    }
}

class ChipAdapter(
    private val onClick: (Int) -> Unit,
) : RecyclerView.Adapter<ChipAdapter.Holder>() {

    private val labels = ArrayList<String>()

    fun submit(list: List<String>) {
        labels.clear()
        labels.addAll(list)
        notifyDataSetChanged()
    }

    class Holder(val view: TextView) : RecyclerView.ViewHolder(view)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chip, parent, false) as TextView
        return Holder(v)
    }

    override fun getItemCount() = labels.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.view.text = labels[position]
        holder.view.setOnClickListener { onClick(position) }
    }
}
