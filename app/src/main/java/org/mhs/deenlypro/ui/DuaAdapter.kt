package org.mhs.deenlypro.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Dua

class DuaAdapter(
    private val categoryLabel: (String) -> String,
    private val onOpen: (Dua) -> Unit,
    private val onFavorite: (Dua) -> Boolean
) : RecyclerView.Adapter<DuaAdapter.VH>() {

    private var items: List<Dua> = emptyList()
    private var favorites: MutableSet<Int> = HashSet()

    fun submit(list: List<Dua>, favs: Set<Int>) {
        items = list
        favorites = HashSet(favs)
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.dua_title)
        val sub: TextView = v.findViewById(R.id.dua_sub)
        val fav: ImageButton = v.findViewById(R.id.dua_fav)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_dua, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val d = items[position]
        val ctx = holder.itemView.context
        holder.title.text = d.title
        var sub = ctx.getString(R.string.doa_meta, categoryLabel(d.category), d.source)
        if (d.repeat > 1) sub += " · " + ctx.getString(R.string.doa_repeat, d.repeat)
        holder.sub.text = sub
        bindFav(holder, d)
        holder.itemView.setOnClickListener { onOpen(d) }
        holder.fav.setOnClickListener {
            val now = onFavorite(d)
            if (now) favorites.add(d.id) else favorites.remove(d.id)
            bindFav(holder, d)
        }
    }

    private fun bindFav(holder: VH, d: Dua) {
        val on = favorites.contains(d.id)
        holder.fav.setImageResource(if (on) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark)
        holder.fav.contentDescription = holder.itemView.context.getString(R.string.doa_save, d.title)
    }
}
