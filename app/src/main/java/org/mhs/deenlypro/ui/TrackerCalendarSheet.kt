package org.mhs.deenlypro.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.graphics.Paint
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.TrackerStore
import org.mhs.deenlypro.util.TimeUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Month view of the prayer tracker: every day shows whether the obligatory prayers were all done,
 * partly done, made up (qadha) or left empty, plus five dots for the individual prayers.
 * Tapping a day reports it through the fragment result [RESULT_KEY] (key [RESULT_DATE], "yyyy-MM-dd").
 */
class TrackerCalendarSheet : BottomSheetDialogFragment() {

    companion object {
        const val RESULT_KEY = "tracker_cal"
        const val RESULT_DATE = "date"
        private const val ARG_DATE = "date"

        fun newInstance(selectedDate: String) = TrackerCalendarSheet().apply {
            arguments = bundleOf(ARG_DATE to selectedDate)
        }
    }

    private enum class State { BLANK, FUTURE, FULL, FULL_QADHA, PARTIAL, MISSED, PLAIN }

    private class Cell(
        val day: Int,
        val date: String,
        val state: State,
        val status: IntArray?,
        val today: Boolean,
        val selected: Boolean,
        val label: String
    )

    private lateinit var store: TrackerStore
    private lateinit var selectedDate: String
    private val month: Calendar = Calendar.getInstance()
    private val adapter = DayAdapter { cell ->
        parentFragmentManager.setFragmentResult(RESULT_KEY, bundleOf(RESULT_DATE to cell.date))
        dismiss()
    }

    private lateinit var monthLabel: TextView
    private lateinit var summary: TextView
    private lateinit var next: View

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.sheet_tracker_calendar, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        store = TrackerStore(requireContext())
        selectedDate = requireArguments().getString(ARG_DATE) ?: TimeUtil.dateString(0)
        month.timeInMillis = TimeUtil.toMillis(selectedDate, "12:00")
        month.set(Calendar.DAY_OF_MONTH, 1)

        monthLabel = view.findViewById(R.id.cal_month)
        summary = view.findViewById(R.id.cal_summary)
        next = view.findViewById(R.id.cal_next)

        // Weekday header, Sunday first (same order as the grid).
        val head = view.findViewById<LinearLayout>(R.id.cal_weekdays)
        for (name in resources.getStringArray(R.array.weekdays_short)) {
            head.addView(TextView(requireContext()).apply {
                text = name
                gravity = android.view.Gravity.CENTER
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.muted))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
        }

        val grid = view.findViewById<RecyclerView>(R.id.cal_grid)
        grid.layoutManager = GridLayoutManager(requireContext(), 7)
        grid.adapter = adapter

        view.findViewById<View>(R.id.cal_prev).setOnClickListener { shift(-1) }
        next.setOnClickListener { shift(1) }
        view.findViewById<View>(R.id.cal_today).setOnClickListener {
            parentFragmentManager.setFragmentResult(RESULT_KEY, bundleOf(RESULT_DATE to TimeUtil.dateString(0)))
            dismiss()
        }
        render()
    }

    private fun shift(by: Int) {
        month.add(Calendar.MONTH, by)
        render()
    }

    private fun render() {
        val ctx = requireContext()
        val today = TimeUtil.dateString(0)
        val first = store.firstRecordedDate()
        val idLocale = Locale("id", "ID")
        monthLabel.text = SimpleDateFormat("MMMM yyyy", idLocale).format(month.time)

        val year = month.get(Calendar.YEAR)
        val mon = month.get(Calendar.MONTH)
        val cur = Calendar.getInstance()
        // No browsing into months that have not started yet.
        next.alpha = if (year == cur.get(Calendar.YEAR) && mon == cur.get(Calendar.MONTH)) 0.3f else 1f
        next.isEnabled = next.alpha == 1f

        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(year, mon, 1)
        val blanks = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = SimpleDateFormat("d MMMM yyyy", idLocale)

        val cells = ArrayList<Cell>()
        repeat(blanks) { cells.add(Cell(0, "", State.BLANK, null, false, false, "")) }
        var full = 0
        var partial = 0
        var missed = 0
        for (d in 1..daysInMonth) {
            cal.set(year, mon, d)
            val date = dateFmt.format(cal.time)
            val label = labelFmt.format(cal.time)
            if (date > today) {
                cells.add(Cell(d, date, State.FUTURE, null, false, false, label))
                continue
            }
            val status = store.wajibStatus(date)
            val doneN = status.count { it != 0 }
            val state = when {
                store.wajibComplete(date) -> if (store.wajibCompleteWithQadha(date)) State.FULL_QADHA else State.FULL
                doneN > 0 -> State.PARTIAL
                // An empty day only counts as "kosong" once it is over and the user had started tracking.
                date != today && first != null && date >= first -> State.MISSED
                else -> State.PLAIN
            }
            when (state) {
                State.FULL, State.FULL_QADHA -> full++
                State.PARTIAL -> partial++
                State.MISSED -> missed++
                else -> {}
            }
            val tracked = state != State.PLAIN || doneN > 0
            cells.add(Cell(d, date, state, if (tracked) status else null, date == today, date == selectedDate, label))
        }
        adapter.submit(cells)
        summary.text = ctx.getString(R.string.trcal_summary, full, partial, missed)
    }

    private class DayAdapter(private val onClick: (Cell) -> Unit) : RecyclerView.Adapter<DayAdapter.VH>() {
        private var cells: List<Cell> = emptyList()

        fun submit(list: List<Cell>) {
            cells = list
            notifyDataSetChanged()
        }

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val num: TextView = v.findViewById(R.id.cal_num)
            val dots: View = v.findViewById(R.id.cal_dots)
            val dot = listOf(R.id.dot0, R.id.dot1, R.id.dot2, R.id.dot3, R.id.dot4).map { v.findViewById<View>(it) }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_tracker_cal_day, parent, false))

        override fun getItemCount() = cells.size

        override fun onBindViewHolder(h: VH, position: Int) {
            val c = cells[position]
            val ctx = h.itemView.context
            h.num.paintFlags = h.num.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
            if (c.state == State.BLANK) {
                h.num.text = ""
                h.num.background = null
                h.dots.visibility = View.INVISIBLE
                h.itemView.background = null
                h.itemView.contentDescription = null
                h.itemView.isClickable = false
                h.itemView.setOnClickListener(null)
                return
            }
            h.num.text = c.day.toString()
            h.itemView.setBackgroundResource(if (c.selected) R.drawable.bg_cal_cell_selected else 0)
            if (c.today) h.num.paintFlags = h.num.paintFlags or Paint.UNDERLINE_TEXT_FLAG

            val ink = ContextCompat.getColor(ctx, R.color.ink)
            when (c.state) {
                State.FUTURE -> {
                    h.num.background = null
                    h.num.setTextColor(ContextCompat.getColor(ctx, R.color.muted))
                    h.num.alpha = 0.45f
                }
                State.FULL -> style(h, R.drawable.bg_day_full, ContextCompat.getColor(ctx, R.color.on_dark))
                State.FULL_QADHA -> style(h, R.drawable.bg_day_full_qadha, ContextCompat.getColor(ctx, R.color.on_dark))
                State.PARTIAL -> style(h, R.drawable.bg_day_partial, ContextCompat.getColor(ctx, R.color.accent))
                State.MISSED -> style(h, R.drawable.bg_day_missed, ContextCompat.getColor(ctx, R.color.missed))
                else -> {
                    h.num.background = null
                    h.num.alpha = 1f
                    h.num.setTextColor(ink)
                }
            }

            val st = c.status
            if (st != null) {
                h.dots.visibility = View.VISIBLE
                for (i in 0 until 5) {
                    h.dot[i].setBackgroundResource(
                        when (st[i]) {
                            2 -> R.drawable.bg_dot_qadha
                            1 -> R.drawable.bg_dot_done
                            else -> R.drawable.bg_dot_none
                        }
                    )
                }
            } else {
                h.dots.visibility = View.INVISIBLE
            }

            h.itemView.contentDescription = when (c.state) {
                State.FULL -> ctx.getString(R.string.trcal_cd_full, c.label)
                State.FULL_QADHA -> ctx.getString(R.string.trcal_cd_qadha, c.label)
                State.PARTIAL -> ctx.getString(R.string.trcal_cd_partial, c.label, st?.count { it != 0 } ?: 0)
                State.MISSED -> ctx.getString(R.string.trcal_cd_missed, c.label)
                else -> ctx.getString(R.string.trcal_cd_plain, c.label)
            }
            if (c.state == State.FUTURE) {
                h.itemView.isClickable = false
                h.itemView.setOnClickListener(null)
            } else {
                h.itemView.isClickable = true
                h.itemView.setOnClickListener { onClick(c) }
            }
        }

        private fun style(h: VH, bg: Int, color: Int) {
            h.num.setBackgroundResource(bg)
            h.num.setTextColor(color)
            h.num.alpha = 1f
        }
    }
}
