package org.mhs.deenlypro.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Hijri
import org.mhs.deenlypro.data.IslamicEvent
import java.util.Calendar

class CalMonthPagerAdapter(
    private val baseYear: Int,
    private val baseMonth: Int,
    private val onDayClick: (year: Int, month: Int, day: DayCell) -> Unit
) : RecyclerView.Adapter<CalMonthPagerAdapter.MonthVH>() {

    companion object {
        const val CENTER_PAGE = 1200
        const val TOTAL_PAGES = 2400
    }

    private var events: List<IslamicEvent> = emptyList()
    private var selectedYear = baseYear
    private var selectedMonth = baseMonth
    private var selectedDay = 0

    fun updateData(events: List<IslamicEvent>, selectedYear: Int, selectedMonth: Int, selectedDay: Int) {
        this.events = events
        this.selectedYear = selectedYear
        this.selectedMonth = selectedMonth
        this.selectedDay = selectedDay
        notifyDataSetChanged()
    }

    fun monthYearForPosition(pos: Int): Pair<Int, Int> {
        val totalMonths = baseYear * 12 + (baseMonth - 1) + (pos - CENTER_PAGE)
        val y = totalMonths / 12
        val m = (totalMonths % 12) + 1
        return Pair(y, m)
    }

    fun positionForMonthYear(y: Int, m: Int): Int {
        val baseTotalMonths = baseYear * 12 + (baseMonth - 1)
        val targetTotalMonths = y * 12 + (m - 1)
        return CENTER_PAGE + (targetTotalMonths - baseTotalMonths)
    }

    class MonthVH(v: View) : RecyclerView.ViewHolder(v) {
        val grid: RecyclerView = v.findViewById(R.id.grid)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MonthVH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_cal_month_page, parent, false)
        val vh = MonthVH(v)
        vh.grid.layoutManager = GridLayoutManager(parent.context, 7)
        vh.grid.isNestedScrollingEnabled = false
        vh.grid.overScrollMode = View.OVER_SCROLL_NEVER
        return vh
    }

    override fun getItemCount(): Int = TOTAL_PAGES

    override fun onBindViewHolder(holder: MonthVH, position: Int) {
        val (year, month) = monthYearForPosition(position)
        val firstMs = Hijri.toMillis(year, month, 1)
        val days = Hijri.daysInMonth(year, month)
        val today = Hijri.fromMillis(System.currentTimeMillis())

        val cal = Calendar.getInstance()
        cal.timeInMillis = firstMs
        val blanks = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY

        val eventDays = events.filter { it.month == month }.map { it.day }.toSet()
        val cells = ArrayList<DayCell>()
        repeat(blanks) { cells.add(DayCell(0, 0, today = false, selected = false, dot = 0)) }

        for (d in 1..days) {
            val c = Calendar.getInstance()
            c.timeInMillis = firstMs
            c.add(Calendar.DAY_OF_YEAR, d - 1)
            val isToday = today.year == year && today.month == month && today.day == d
            val isSelected = selectedYear == year && selectedMonth == month && selectedDay == d
            val dot = when {
                eventDays.contains(d) -> 1
                d in 13..15 -> 2
                else -> 0
            }
            cells.add(DayCell(d, c.get(Calendar.DAY_OF_MONTH), isToday, isSelected, dot))
        }

        val dayAdapter = CalDayAdapter { cell ->
            if (cell.hijri != 0) {
                onDayClick(year, month, cell)
            }
        }
        holder.grid.adapter = dayAdapter
        dayAdapter.submit(cells)
    }
}
