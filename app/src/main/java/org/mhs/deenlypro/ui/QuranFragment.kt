package org.mhs.deenlypro.ui

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.data.QuranRepository
import org.mhs.deenlypro.data.SurahData

class QuranFragment : Fragment(R.layout.fragment_quran) {

    private val adapter = RowAdapter()
    private var mode = 0 // 0 = surah, 1 = juz, 2 = bookmarks, 3 = search_ayah
    private var query = ""

    private lateinit var header: View
    private lateinit var segSurah: TextView
    private lateinit var segJuz: TextView
    private lateinit var segBookmarks: TextView
    private lateinit var segSearchAyah: TextView
    private lateinit var emptyText: TextView
    private lateinit var search: EditText
    private lateinit var clearSearch: ImageButton

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        header = view.findViewById(R.id.header)
        header.applyTopInset()
        segSurah = header.findViewById(R.id.seg_surah)
        segJuz = header.findViewById(R.id.seg_juz)
        segBookmarks = header.findViewById(R.id.seg_bookmarks)
        segSearchAyah = header.findViewById(R.id.seg_search_ayah)
        emptyText = header.findViewById(R.id.empty_text)
        search = header.findViewById(R.id.search)
        clearSearch = header.findViewById(R.id.clear_search)
        clearSearch.visibility = if (search.text.isNullOrEmpty()) View.GONE else View.VISIBLE

        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        segSurah.setOnClickListener { setMode(0) }
        segJuz.setOnClickListener { setMode(1) }
        segBookmarks.setOnClickListener { setMode(2) }
        segSearchAyah.setOnClickListener { setMode(3) }
        search.doAfterTextChanged {
            query = it?.toString()?.trim().orEmpty()
            clearSearch.visibility = if (it.isNullOrEmpty()) View.GONE else View.VISIBLE
            rebuild()
        }
        clearSearch.setOnClickListener { search.text?.clear() }

        val open = View.OnClickListener {
            val prefs = Prefs(requireContext())
            val s = if (prefs.lastSurah == 0) 1 else prefs.lastSurah
            val a = if (prefs.lastSurah == 0) 1 else prefs.lastAyah
            startActivity(ReaderActivity.intent(requireContext(), s, a))
        }
        header.findViewById<View>(R.id.last_read).setOnClickListener(open)
        header.findViewById<View>(R.id.lr_button).setOnClickListener(open)

        setMode(0)
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden) refreshDynamic()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) refreshDynamic()
    }

    private fun refreshDynamic() {
        bindLastRead()
        if (mode == 2 || mode == 3) rebuild()
    }

    private fun setMode(m: Int) {
        mode = m
        segSurah.isSelected = m == 0
        segJuz.isSelected = m == 1
        segBookmarks.isSelected = m == 2
        segSearchAyah.isSelected = m == 3
        search.hint = getString(if (m == 3) R.string.quran_search_ayah_hint else R.string.quran_search_hint)
        search.visibility = View.VISIBLE
        bindLastRead()
        rebuild()
    }

    private fun bindLastRead() {
        if (!::header.isInitialized) return
        val prefs = Prefs(requireContext())
        val title = header.findViewById<TextView>(R.id.lr_title)
        val sub = header.findViewById<TextView>(R.id.lr_sub)
        val button = header.findViewById<TextView>(R.id.lr_button)
        if (prefs.lastSurah == 0) {
            title.text = SurahData.byNumber(1).latin
            sub.setText(R.string.quran_start_hint)
            button.setText(R.string.quran_start)
        } else {
            val meta = SurahData.byNumber(prefs.lastSurah)
            title.text = meta.latin
            sub.text = getString(R.string.quran_last_sub, prefs.lastAyah, SurahData.juzOf(prefs.lastSurah, prefs.lastAyah))
            button.setText(R.string.quran_resume)
        }
    }

    private fun open(surah: Int, ayah: Int) {
        startActivity(ReaderActivity.intent(requireContext(), surah, ayah))
    }

    private fun rebuild() {
        val ctx = context ?: return
        val rows = ArrayList<RowItem>()
        when (mode) {
            0 -> {
                val q = query.lowercase()
                for (s in SurahData.all) {
                    if (q.isNotEmpty() && !(s.latin.lowercase().contains(q) || s.arabic.contains(q) ||
                            s.number.toString() == q)) continue
                    val place = getString(if (s.medinan) R.string.quran_medinan else R.string.quran_meccan)
                    rows.add(
                        RowItem(
                            s.number.toString(), s.latin,
                            getString(R.string.quran_surah_meta, place, s.ayahCount), s.arabic
                        ) { open(s.number, 1) }
                    )
                }
                setEmpty(if (rows.isEmpty()) getString(R.string.quran_no_results) else null)
            }
            1 -> {
                for (i in SurahData.juzStarts.indices) {
                    val start = SurahData.juzStarts[i]
                    val meta = SurahData.byNumber(start[0])
                    val juz = i + 1
                    if (query.isNotEmpty() && juz.toString() != query) continue
                    rows.add(
                        RowItem(
                            juz.toString(), getString(R.string.quran_juz_title, juz),
                            getString(R.string.quran_juz_sub, meta.latin, start[1]), meta.arabic
                        ) { open(start[0], start[1]) }
                    )
                }
                setEmpty(if (rows.isEmpty()) getString(R.string.quran_no_results) else null)
            }
            2 -> {
                for ((s, a) in Prefs(ctx).bookmarks()) {
                    val meta = SurahData.byNumber(s)
                    if (query.isNotEmpty() && !meta.latin.lowercase().contains(query.lowercase())) continue
                    rows.add(
                        RowItem(
                            s.toString(), meta.latin,
                            getString(R.string.quran_bookmark_sub, meta.latin, a), meta.arabic
                        ) { open(s, a) }
                    )
                }
                setEmpty(if (rows.isEmpty()) getString(R.string.quran_no_bookmarks) else null)
            }
            else -> {
                val results = QuranRepository.searchTranslation(ctx, query)
                for (res in results) {
                    rows.add(
                        RowItem(
                            "${res.surahNumber}:${res.ayahNumber}",
                            "QS. ${res.surahLatin} : Ayat ${res.ayahNumber}",
                            res.translation,
                            res.arabic,
                            isAyahSearch = true
                        ) { open(res.surahNumber, res.ayahNumber) }
                    )
                }
                setEmpty(
                    if (rows.isEmpty()) {
                        if (query.isBlank()) "Ketik kata kunci untuk mencari ayat (misal: sabar, rezeki, surga)."
                        else getString(R.string.quran_no_search_ayah_results)
                    } else null
                )
            }
        }
        adapter.submit(rows)
        view?.findViewById<RecyclerView>(R.id.list)?.scrollToPosition(0)
    }

    private fun setEmpty(text: String?) {
        if (text == null) {
            emptyText.visibility = View.GONE
        } else {
            emptyText.text = text
            emptyText.visibility = View.VISIBLE
        }
    }
}
