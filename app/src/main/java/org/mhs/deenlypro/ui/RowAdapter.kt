package org.mhs.deenlypro.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R

class RowItem(
    val badge: String,
    val title: String,
    val sub: String,
    val arabic: String,
    val arabicName: String = "",
    val isAyahSearch: Boolean = false,
    val onClick: () -> Unit
)

class RowAdapter : RecyclerView.Adapter<RowAdapter.VH>() {

    private var items: List<RowItem> = emptyList()

    fun submit(list: List<RowItem>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val badge: TextView = v.findViewById(R.id.row_badge)
        val title: TextView = v.findViewById(R.id.row_title)
        val sub: TextView = v.findViewById(R.id.row_sub)
        val arabic: TextView = v.findViewById(R.id.row_arabic)
        val arabicName: TextView? = v.findViewById(R.id.row_arabic_name)
    }

    override fun getItemViewType(position: Int): Int = if (items[position].isAyahSearch) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val layout = if (viewType == 1) R.layout.item_search_ayah else R.layout.item_row
        return VH(LayoutInflater.from(parent.context).inflate(layout, parent, false))
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.badge.text = item.badge
        holder.title.text = item.title
        holder.sub.text = item.sub
        holder.arabic.text = item.arabic
        holder.arabicName?.text = item.arabicName
        holder.itemView.setOnClickListener { item.onClick() }
    }
}
