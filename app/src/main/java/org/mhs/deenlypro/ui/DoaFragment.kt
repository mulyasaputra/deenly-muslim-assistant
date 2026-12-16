package org.mhs.deenlypro.ui

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Dua
import org.mhs.deenlypro.data.DuaRepository
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.util.Bg
import org.mhs.deenlypro.util.Haptics

class DoaFragment : Fragment(R.layout.fragment_doa) {

    private var all: List<Dua>? = null
    private var category = ALL
    private var query = ""
    private var pendingCategory: String? = null

    private val chipViews = LinkedHashMap<String, TextView>()
    private lateinit var adapter: DuaAdapter
    private lateinit var header: View
    private lateinit var status: TextView
    private lateinit var prefs: Prefs
    private lateinit var tasbihCount: TextView
    private lateinit var tasbihTarget: TextView
    private lateinit var catIds: Array<String>
    private lateinit var catNames: Array<String>

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        header = view.findViewById(R.id.header)
        header.applyTopInset()
        prefs = Prefs(requireContext())
        catIds = resources.getStringArray(R.array.dua_cat_ids)
        catNames = resources.getStringArray(R.array.dua_cat_names)
        status = header.findViewById(R.id.doa_status)

        adapter = DuaAdapter(
            categoryLabel = { id -> labelFor(id) },
            onOpen = { DuaSheet.show(requireContext(), it, labelFor(it.category)) },
            onFavorite = { prefs.toggleFavoriteDua(it.id) }
        )
        val list = view.findViewById<RecyclerView>(R.id.doa_list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        buildChips(header.findViewById(R.id.chips))
        val search = header.findViewById<EditText>(R.id.search)
        val clearSearch = header.findViewById<ImageButton>(R.id.clear_search)
        clearSearch.visibility = if (search.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        search.doAfterTextChanged {
            query = it?.toString()?.trim().orEmpty()
            clearSearch.visibility = if (it.isNullOrEmpty()) View.GONE else View.VISIBLE
            applyFilter()
        }
        clearSearch.setOnClickListener { search.text?.clear() }
        setupTasbih(header)

        pendingCategory?.let { category = it; pendingCategory = null }
        updateChipSelection()
        load()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        // Favorites may have changed elsewhere; keep the Favorit chip accurate.
        if (!hidden && category == FAV) applyFilter()
    }

    /** Called from the home screen shortcuts. */
    fun selectCategory(id: String) {
        if (view == null) {
            pendingCategory = id
            return
        }
        category = id
        updateChipSelection()
        applyFilter()
    }

    private fun labelFor(id: String): String {
        val i = catIds.indexOf(id)
        return if (i >= 0) catNames[i] else id
    }

    private fun buildChips(container: LinearLayout) {
        val inflater = LayoutInflater.from(requireContext())
        val entries = ArrayList<Pair<String, String>>()
        entries.add(Pair(ALL, getString(R.string.doa_chip_all)))
        entries.add(Pair(FAV, getString(R.string.doa_chip_favorites)))
        for (i in catIds.indices) entries.add(Pair(catIds[i], catNames[i]))
        for ((id, label) in entries) {
            val chip = inflater.inflate(R.layout.item_chip, container, false) as TextView
            chip.text = label
            chip.setOnClickListener { selectCategory(id) }
            container.addView(chip)
            chipViews[id] = chip
        }
    }

    private fun updateChipSelection() {
        for ((id, chip) in chipViews) chip.isSelected = id == category
        chipViews[category]?.let { chip ->
            (chip.parent.parent as? android.widget.HorizontalScrollView)?.post {
                (chip.parent.parent as android.widget.HorizontalScrollView)
                    .smoothScrollTo(maxOf(0, chip.left - requireContext().dp(24)), 0)
            }
        }
    }

    private fun load() {
        val app = requireContext().applicationContext
        status.visibility = View.VISIBLE
        status.setText(R.string.doa_loading)
        status.setOnClickListener(null)
        Bg.load({ DuaRepository.getAll(app) }) { res, err ->
            if (view == null || !isAdded) return@load
            if (res == null || err != null) {
                status.setText(R.string.doa_error)
                status.setOnClickListener { load() }
                return@load
            }
            all = res
            applyFilter()
        }
    }

    private fun applyFilter() {
        val source = all ?: return
        val favs = prefs.favoriteDuas()
        val q = query.lowercase()
        val out = source.filter { d ->
            val inCategory = when (category) {
                ALL -> true
                FAV -> favs.contains(d.id)
                else -> d.category == category
            }
            inCategory && (q.isEmpty() ||
                d.title.lowercase().contains(q) ||
                d.translation.lowercase().contains(q) ||
                d.translit.lowercase().contains(q))
        }
        adapter.submit(out, favs)
        if (out.isEmpty()) {
            status.visibility = View.VISIBLE
            status.setOnClickListener(null)
            status.setText(if (category == FAV && q.isEmpty()) R.string.doa_empty_favorites else R.string.doa_empty)
        } else {
            status.visibility = View.GONE
        }
    }

    private fun setupTasbih(view: View) {
        tasbihCount = view.findViewById(R.id.tasbih_count)
        tasbihTarget = view.findViewById(R.id.tasbih_target)
        bindTasbih()
        val tap = view.findViewById<View>(R.id.tasbih_tap)
        tap.setOnClickListener {
            val target = prefs.tasbihTarget
            // After reaching the target the next tap starts a new round from 1.
            val next = if (prefs.tasbihCount >= target) 1 else prefs.tasbihCount + 1
            prefs.tasbihCount = next
            bindTasbih()
            if (next == target) {
                Haptics.milestone(requireContext())
                tap.announceForAccessibility(getString(R.string.doa_tasbih_done, target))
            } else {
                tap.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            }
        }
        view.findViewById<View>(R.id.tasbih_reset).setOnClickListener {
            prefs.tasbihCount = 0
            bindTasbih()
        }
        tasbihTarget.setOnClickListener {
            val options = intArrayOf(33, 99, 100)
            val idx = options.indexOf(prefs.tasbihTarget)
            prefs.tasbihTarget = options[(idx + 1) % options.size]
            bindTasbih()
        }
    }

    private fun bindTasbih() {
        val done = prefs.tasbihCount >= prefs.tasbihTarget
        tasbihCount.text = getString(R.string.doa_tasbih_count, prefs.tasbihCount)
        tasbihCount.setTextColor(
            ContextCompat.getColor(requireContext(), if (done) R.color.gold else R.color.on_dark)
        )
        tasbihTarget.text = getString(R.string.doa_tasbih_target, prefs.tasbihTarget)
        header.findViewById<TextView>(R.id.tasbih_tap)?.setText(if (done) R.string.doa_tap_again else R.string.doa_tap)
    }

    companion object {
        private const val ALL = ""
        private const val FAV = "__fav"
    }
}
