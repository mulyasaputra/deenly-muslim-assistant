package org.mhs.deenlypro.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R

/** @param hijri 0 for an empty leading cell. @param dot 0 = none, 1 = event, 2 = Ayyamul Bidh. */
class DayCell(
    val hijri: Int,
    val greg: Int,
    val today: Boolean,
    val selected: Boolean = false,
    val dot: Int = 0
)

class CalDayAdapter(
    private val onDayClick: (DayCell) -> Unit = {}
) : RecyclerView.Adapter<CalDayAdapter.VH>() {

    private var cells: List<DayCell> = emptyList()

    fun submit(list: List<DayCell>) {
        cells = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val hijri: TextView = v.findViewById(R.id.hijri_day)
        val greg: TextView = v.findViewById(R.id.greg_day)
        val dot: View = v.findViewById(R.id.dot)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_cal_day, parent, false))

    override fun getItemCount(): Int = cells.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = cells[position]
        val ctx = holder.itemView.context
        if (c.hijri == 0) {
            holder.hijri.text = ""
            holder.greg.text = ""
            holder.dot.visibility = View.INVISIBLE
            holder.itemView.background = null
            holder.itemView.contentDescription = null
            holder.itemView.setOnClickListener(null)
            holder.itemView.isClickable = false
            return
        }
        holder.hijri.text = c.hijri.toString()
        holder.greg.text = c.greg.toString()
        holder.itemView.contentDescription = "${c.hijri} (${c.greg})"
        holder.itemView.isClickable = true
        holder.itemView.setOnClickListener { onDayClick(c) }

        if (c.today) {
            if (c.selected) {
                holder.itemView.setBackgroundResource(R.drawable.bg_cal_today_selected)
            } else {
                holder.itemView.setBackgroundResource(R.drawable.bg_cal_today)
            }
            holder.hijri.setTextColor(ContextCompat.getColor(ctx, R.color.on_dark))
            holder.greg.setTextColor(ContextCompat.getColor(ctx, R.color.on_dark_muted))
        } else if (c.selected) {
            holder.itemView.setBackgroundResource(R.drawable.bg_cal_selected)
            holder.hijri.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
            holder.greg.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
        } else {
            holder.itemView.background = null
            holder.hijri.setTextColor(ContextCompat.getColor(ctx, R.color.ink))
            holder.greg.setTextColor(ContextCompat.getColor(ctx, R.color.muted))
        }

        when (c.dot) {
            1 -> {
                holder.dot.setBackgroundResource(R.drawable.bg_cal_dot_event)
                holder.dot.visibility = View.VISIBLE
            }
            2 -> {
                holder.dot.setBackgroundResource(R.drawable.bg_cal_dot_bidh)
                holder.dot.visibility = View.VISIBLE
            }
            else -> holder.dot.visibility = View.INVISIBLE
        }
    }
}
