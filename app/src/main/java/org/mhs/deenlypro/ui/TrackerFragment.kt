package org.mhs.deenlypro.ui

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.DayTimes
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.data.PrayerRepository
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.data.TrackItem
import org.mhs.deenlypro.data.TrackerStore
import org.mhs.deenlypro.util.Bg
import org.mhs.deenlypro.util.TimeUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TrackerFragment : Fragment(R.layout.fragment_tracker) {

    /** 0 = today, negative = days in the past (the week strip covers -6 .. 0, the calendar reaches further back). */
    private var offset = 0
    private var dayTimes: DayTimes? = null
    private lateinit var store: TrackerStore

    private val dayViews = ArrayList<View>()

    private lateinit var caption: TextView
    private lateinit var title: TextView
    private lateinit var streak: TextView
    private lateinit var ring: RingProgressView
    private lateinit var ringText: TextView
    private lateinit var listWajib: LinearLayout
    private lateinit var listSunnah: LinearLayout

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        store = TrackerStore(requireContext())
        view.findViewById<View>(R.id.header).applyTopInset()
        caption = view.findViewById(R.id.tr_caption)
        title = view.findViewById(R.id.tr_title)
        streak = view.findViewById(R.id.tr_streak)
        ring = view.findViewById(R.id.tr_ring)
        ringText = view.findViewById(R.id.tr_ring_text)
        listWajib = view.findViewById(R.id.list_wajib)
        listSunnah = view.findViewById(R.id.list_sunnah)

        val inflater = LayoutInflater.from(requireContext())
        val weekBox = view.findViewById<LinearLayout>(R.id.week_box)
        for (i in 0..6) {
            val off = i - 6
            val cell = inflater.inflate(R.layout.item_tracker_day, weekBox, false)
            cell.setOnClickListener {
                offset = off
                loadTimes()
            }
            weekBox.addView(cell)
            dayViews.add(cell)
        }
        view.findViewById<View>(R.id.btn_calendar).setOnClickListener {
            TrackerCalendarSheet.newInstance(TimeUtil.dateString(offset)).show(parentFragmentManager, "tracker_cal")
        }
        parentFragmentManager.setFragmentResultListener(TrackerCalendarSheet.RESULT_KEY, viewLifecycleOwner) { _, b ->
            val picked = b.getString(TrackerCalendarSheet.RESULT_DATE) ?: return@setFragmentResultListener
            // The calendar can reach any past day, not only the week strip's range.
            offset = minOf(0, TimeUtil.daysBetween(System.currentTimeMillis(), TimeUtil.toMillis(picked, "12:00")))
            loadTimes()
        }
        render()
        loadTimes()
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden && view != null) loadTimes()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && view != null) {
            offset = 0
            loadTimes()
        }
    }

    /** Prayer times are only needed for the clock labels and to block marking a prayer that has not begun. */
    private fun loadTimes() {
        val app = requireContext().applicationContext
        val date = TimeUtil.dateString(offset)
        render()
        Bg.load({
            PrayerRepository.cachedDay(app, LocationHelper.resolveCached(app), date)
        }) { res, _ ->
            if (view == null || !isAdded) return@load
            dayTimes = res
            render()
        }
    }

    /** True (after showing a hint) when today's prayer has not begun yet and so cannot be ticked. */
    private fun blockedUntilTime(item: TrackItem, date: String): Boolean {
        val times = dayTimes?.takeIf { it.date == date }
        val prayer = item.prayer
        if (item.wajib && prayer != null && !store.isDone(date, item) && offset == 0 && times != null &&
            System.currentTimeMillis() < times.millis(prayer)
        ) {
            Toast.makeText(requireContext(), getString(R.string.tracker_not_yet, getString(item.label)), Toast.LENGTH_SHORT).show()
            return true
        }
        return false
    }

    private fun onItemClicked(item: TrackItem, row: View) {
        val date = TimeUtil.dateString(offset)
        if (blockedUntilTime(item, date)) return
        store.toggle(date, item)
        row.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        render()
    }

    /** Long press (obligatory prayers except Jumat): mark as qadha (gold); long press again to go back to a plain tick. */
    private fun onItemLongClicked(item: TrackItem, row: View): Boolean {
        val date = TimeUtil.dateString(offset)
        if (blockedUntilTime(item, date)) return true
        store.toggleQadha(date, item)
        render()
        return true
    }

    /** Secondary line of a row: the clock time for obligatory prayers, a short note for sunnah prayers. */
    private fun rowCaption(item: TrackItem, times: DayTimes?): String? {
        val ctx = requireContext()
        fun show(ms: Long) = TimeUtil.display(ctx, TimeUtil.clock(ms))
        return when (item) {
            TrackItem.JUMAT -> {
                val note = getString(item.note)
                if (times != null) getString(R.string.tracker_note_with_time, TimeUtil.display(ctx, times.clock(Prayer.DHUHR)), note) else note
            }
            TrackItem.DUHA -> {
                if (times != null) {
                    val start = times.millis(Prayer.SUNRISE) + 20 * 60_000L
                    val end = times.millis(Prayer.DHUHR) - 10 * 60_000L
                    getString(R.string.track_note_duha_time, getString(R.string.home_range, show(start), show(end)))
                } else getString(item.note)
            }
            else -> {
                val prayer = item.prayer
                if (item.wajib && prayer != null) times?.let { TimeUtil.display(ctx, it.clock(prayer)) }
                else if (item.note != 0) getString(item.note) else null
            }
        }
    }

    private fun fillList(box: LinearLayout, date: String, wajib: Boolean, times: DayTimes?) {
        box.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        val items = store.items(date, wajib)
        for ((index, item) in items.withIndex()) {
            val row = inflater.inflate(R.layout.item_tracker_prayer, box, false)
            row.findViewById<TextView>(R.id.tracker_name).setText(item.label)
            val qadha = store.isQadha(date, item)
            val baseCap = rowCaption(item, times)
            val qadhaLabel = getString(R.string.tracker_qadha)
            val cap = when {
                !qadha -> baseCap
                baseCap.isNullOrEmpty() -> qadhaLabel
                else -> getString(R.string.tracker_note_with_time, baseCap, qadhaLabel)
            }
            val time = row.findViewById<TextView>(R.id.tracker_time)
            time.text = cap ?: ""
            time.visibility = if (cap != null) View.VISIBLE else View.GONE
            row.findViewById<View>(R.id.tracker_divider).visibility =
                if (index == items.size - 1) View.GONE else View.VISIBLE
            val done = store.isDone(date, item)
            row.findViewById<FrameLayout>(R.id.tracker_check_bg).setBackgroundResource(
                when {
                    qadha -> R.drawable.bg_day_qadha
                    done -> R.drawable.bg_day_full
                    else -> R.drawable.bg_day_empty
                }
            )
            row.findViewById<ImageView>(R.id.tracker_check).visibility = if (done) View.VISIBLE else View.INVISIBLE
            row.contentDescription = getString(
                when {
                    qadha -> R.string.tracker_qadha_cd
                    done -> R.string.tracker_done_cd
                    else -> R.string.tracker_not_done_cd
                }, getString(item.label)
            )
            row.setOnClickListener { onItemClicked(item, row) }
            if (item.canQadha) {
                row.setOnLongClickListener { onItemLongClicked(item, row) }
            } else {
                row.setOnLongClickListener(null)
                row.isLongClickable = false
            }
            box.addView(row)
        }
    }

    private fun render() {
        val ctx = context ?: return
        val v = view ?: return
        val date = TimeUtil.dateString(offset)
        val done = store.doneCount(date)
        val total = store.totalCount(date)

        caption.text = when (offset) {
            0 -> getString(R.string.tracker_today)
            -1 -> getString(R.string.tracker_yesterday)
            else -> {
                val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
                val sameYear = day.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)
                SimpleDateFormat(if (sameYear) "EEEE, d MMM" else "EEEE, d MMM yyyy", Locale("id", "ID")).format(day.time)
            }
        }
        title.text = getString(R.string.tracker_progress, done, total)
        ring.setProgress(done, total)
        ringText.text = done.toString()
        val run = store.streak()
        streak.text = if (run > 0) getString(R.string.tracker_streak, run) else getString(R.string.tracker_streak_none)

        // Week strip: number = everything done that day; solid green = all obligatory prayers done;
        // green with a gold ring = all done, but at least one was made up (qadha).
        val names = resources.getStringArray(R.array.weekdays_short)
        for ((i, cell) in dayViews.withIndex()) {
            val off = i - 6
            val d = TimeUtil.dateString(off)
            val c = store.doneCount(d)
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, off) }
            val label = names[cal.get(Calendar.DAY_OF_WEEK) - 1]
            cell.findViewById<TextView>(R.id.day_label).text = label
            val circle = cell.findViewById<TextView>(R.id.day_circle)
            circle.text = c.toString()
            val withQadha = store.wajibCompleteWithQadha(d)
            when {
                store.wajibComplete(d) -> {
                    circle.setBackgroundResource(if (withQadha) R.drawable.bg_day_full_qadha else R.drawable.bg_day_full)
                    circle.setTextColor(ContextCompat.getColor(ctx, R.color.on_dark))
                }
                c > 0 -> {
                    circle.setBackgroundResource(R.drawable.bg_day_partial)
                    circle.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
                }
                else -> {
                    circle.setBackgroundResource(R.drawable.bg_day_empty)
                    circle.setTextColor(ContextCompat.getColor(ctx, R.color.muted))
                }
            }
            cell.findViewById<View>(R.id.day_dot).visibility = if (off == offset) View.VISIBLE else View.INVISIBLE
            cell.contentDescription = getString(
                if (withQadha) R.string.tracker_day_qadha_cd else R.string.tracker_day_cd, label, c
            )
        }

        // Two separate lists, one combined progress above
        val prefs = Prefs(requireContext())
        val times = dayTimes?.takeIf { it.date == date }
        fillList(listWajib, date, true, times)
        v.findViewById<TextView>(R.id.sec_wajib_count).text =
            getString(R.string.tracker_section_count, store.doneCount(date, true), store.totalCount(date, true))

        val secSunnahHeader = v.findViewById<View>(R.id.sec_sunnah_header)
        if (prefs.showSunnah) {
            secSunnahHeader.visibility = View.VISIBLE
            listSunnah.visibility = View.VISIBLE
            fillList(listSunnah, date, false, times)
            v.findViewById<TextView>(R.id.sec_sunnah_count).text =
                getString(R.string.tracker_section_count, store.doneCount(date, false), store.totalCount(date, false))
        } else {
            secSunnahHeader.visibility = View.GONE
            listSunnah.visibility = View.GONE
        }

        // Stats
        v.findViewById<TextView>(R.id.stat_week).text = getString(R.string.tracker_percent, store.percentLast(7))
        val dayOfMonth = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        v.findViewById<TextView>(R.id.stat_month).text = getString(R.string.tracker_percent, store.percentLast(dayOfMonth))
        v.findViewById<TextView>(R.id.stat_best).text = getString(R.string.tracker_days, store.bestStreak())
    }
}
