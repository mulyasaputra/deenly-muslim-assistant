package org.mhs.deenlypro.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Ayah
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.util.TranslitUtil

class AyahAdapter(
    private val surah: Int,
    private val prefs: Prefs,
    private val onToggleBookmark: (Int, Boolean) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var ayahs: List<Ayah> = emptyList()
    private val hasBismillah = surah != 1 && surah != 9

    fun submit(list: List<Ayah>) {
        ayahs = list
        notifyDataSetChanged()
    }

    /** Position in the list of an ayah number (accounts for the bismillah header). */
    fun positionOf(ayah: Int): Int {
        val idx = ayahs.indexOfFirst { it.number == ayah }.let { if (it < 0) 0 else it }
        return idx + if (hasBismillah) 1 else 0
    }

    fun ayahAt(position: Int): Int? {
        val idx = position - if (hasBismillah) 1 else 0
        return ayahs.getOrNull(idx)?.number
    }

    override fun getItemViewType(position: Int): Int = if (hasBismillah && position == 0) 0 else 1

    override fun getItemCount(): Int = if (ayahs.isEmpty()) 0 else ayahs.size + if (hasBismillah) 1 else 0

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v)

    class AyahVH(v: View) : RecyclerView.ViewHolder(v) {
        val number: TextView = v.findViewById(R.id.ayah_number)
        val arabic: TextView = v.findViewById(R.id.ayah_arabic)
        val translit: TextView = v.findViewById(R.id.ayah_translit)
        val translation: TextView = v.findViewById(R.id.ayah_translation)
        val mark: View = v.findViewById(R.id.ayah_mark)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) HeaderVH(inflater.inflate(R.layout.item_bismillah, parent, false))
        else AyahVH(inflater.inflate(R.layout.item_ayah, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder !is AyahVH) return
        val number = ayahAt(position) ?: return
        val ayah = ayahs.first { it.number == number }
        holder.number.text = ayah.number.toString()
        val sizes = intArrayOf(24, 28, 32)
        holder.arabic.textSize = sizes[prefs.arabicSize.coerceIn(0, 2)].toFloat()
        holder.arabic.text = ayah.arabic
        holder.translit.visibility = if (prefs.showTranslit && ayah.translit.isNotBlank()) View.VISIBLE else View.GONE
        holder.translit.text = TranslitUtil.format(ayah.translit, prefs.translitStyle)
        holder.translation.text = ayah.translation
        holder.mark.visibility = if (prefs.isBookmarked(surah, number)) View.VISIBLE else View.GONE
        holder.itemView.setOnLongClickListener {
            val now = prefs.toggleBookmark(surah, number)
            holder.mark.visibility = if (now) View.VISIBLE else View.GONE
            onToggleBookmark(number, now)
            true
        }
    }
}
