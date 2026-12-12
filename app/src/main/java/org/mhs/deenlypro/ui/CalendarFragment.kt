package org.mhs.deenlypro.ui

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.viewpager2.widget.ViewPager2
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.EventsRepository
import org.mhs.deenlypro.data.Hijri
import org.mhs.deenlypro.data.IslamicEvent
import org.mhs.deenlypro.util.Bg
import org.mhs.deenlypro.util.TimeUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class CalendarFragment : Fragment(R.layout.fragment_calendar) {

    private var todayHijriYear = 0
    private var todayHijriMonth = 0
    private var todayHijriDay = 0

    private var year = 0
    private var month = 0
    private var selectedDay = 0
    private var events: List<IslamicEvent> = emptyList()

    private lateinit var calendarPager: ViewPager2
    private lateinit var monthPagerAdapter: CalMonthPagerAdapter

    private lateinit var monthTitle: TextView
    private lateinit var monthSub: TextView
    private lateinit var eventsBox: LinearLayout
    private lateinit var selectedDateTitle: TextView
    private lateinit var selectedDateEventsBox: LinearLayout
    private lateinit var selectedDateSection: LinearLayout

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.findViewById<View>(R.id.content).applyTopInset()
        monthTitle = view.findViewById(R.id.month_title)
        monthSub = view.findViewById(R.id.month_sub)
        eventsBox = view.findViewById(R.id.events)
        selectedDateTitle = view.findViewById(R.id.selected_date_title)
        selectedDateEventsBox = view.findViewById(R.id.selected_date_events)
        selectedDateSection = view.findViewById(R.id.selected_date_section)
        calendarPager = view.findViewById(R.id.calendar_pager)

        val weekdays = view.findViewById<LinearLayout>(R.id.weekdays)
        for (name in resources.getStringArray(R.array.weekdays_short)) {
            val t = TextView(requireContext())
            t.text = name
            t.gravity = Gravity.CENTER
            t.textSize = 12f
            t.setTextColor(requireContext().getColor(R.color.muted))
            t.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            weekdays.addView(t)
        }

        val todayHijri = Hijri.fromMillis(System.currentTimeMillis())
        todayHijriYear = todayHijri.year
        todayHijriMonth = todayHijri.month
        todayHijriDay = todayHijri.day

        year = todayHijriYear
        month = todayHijriMonth
        selectedDay = todayHijriDay

        monthPagerAdapter = CalMonthPagerAdapter(todayHijriYear, todayHijriMonth) { y, m, cell ->
            if (cell.hijri != 0) {
                year = y
                month = m
                selectedDay = cell.hijri
                updateUI()
            }
        }
        calendarPager.adapter = monthPagerAdapter
        calendarPager.setCurrentItem(CalMonthPagerAdapter.CENTER_PAGE, false)

        calendarPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                val (y, m) = monthPagerAdapter.monthYearForPosition(position)
                if (y != year || m != month) {
                    year = y
                    month = m
                    selectedDay = if (y == todayHijriYear && m == todayHijriMonth) todayHijriDay else 1
                    updateUI()
                }
            }
        })

        view.findViewById<View>(R.id.btn_prev).setOnClickListener {
            calendarPager.setCurrentItem(calendarPager.currentItem - 1, true)
        }
        view.findViewById<View>(R.id.btn_next).setOnClickListener {
            calendarPager.setCurrentItem(calendarPager.currentItem + 1, true)
        }
        view.findViewById<View>(R.id.month_header).setOnClickListener { goToday() }
        view.findViewById<View>(R.id.btn_today).setOnClickListener { goToday() }

        updateHeader()
        renderSelectedDateEvents()

        val app = requireContext().applicationContext
        Bg.load({ EventsRepository.load(app) }) { list: List<IslamicEvent>?, _ ->
            if (list != null && this.view != null && isAdded) {
                events = list
                updateUI()
                renderUpcoming()
            }
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) {
            renderSelectedDateEvents()
            renderUpcoming()
        }
    }

    private fun goToday() {
        val t = Hijri.fromMillis(System.currentTimeMillis())
        todayHijriYear = t.year
        todayHijriMonth = t.month
        todayHijriDay = t.day
        year = t.year
        month = t.month
        selectedDay = t.day

        val targetPos = monthPagerAdapter.positionForMonthYear(year, month)
        calendarPager.setCurrentItem(targetPos, true)
        updateUI()
    }

    private fun updateUI() {
        monthPagerAdapter.updateData(events, year, month, selectedDay)
        updateHeader()
        renderSelectedDateEvents()
    }

    private fun updateHeader() {
        val ctx = context ?: return
        val firstMs = Hijri.toMillis(year, month, 1)
        val days = Hijri.daysInMonth(year, month)
        monthTitle.text = getString(R.string.cal_month_title, Hijri.monthName(ctx, month), year)
        val lastMs = firstMs + (days - 1) * 86_400_000L
        val a = TimeUtil.shortMonthYear(firstMs)
        val b = TimeUtil.shortMonthYear(lastMs)
        monthSub.text = if (a == b) a else getString(R.string.cal_greg_range, a, b)
    }

    private fun renderSelectedDateEvents() {
        val ctx = context ?: return
        if (view == null || !isAdded) return

        selectedDateEventsBox.removeAllViews()

        if (selectedDay <= 0) {
            selectedDateSection.visibility = View.GONE
            return
        }
        selectedDateSection.visibility = View.VISIBLE

        val firstMs = Hijri.toMillis(year, month, 1)
        val selectedMs = firstMs + (selectedDay - 1) * 86_400_000L
        val fmtDate = SimpleDateFormat("d MMMM yyyy", Locale("id", "ID"))
        val gregStr = fmtDate.format(selectedMs)
        val hijriStr = "$selectedDay ${Hijri.monthName(ctx, month)} $year H"

        selectedDateTitle.text = getString(R.string.cal_selected_title, hijriStr)

        val cal = Calendar.getInstance()
        cal.timeInMillis = selectedMs
        val dow = cal.get(Calendar.DAY_OF_WEEK)

        val inflater = LayoutInflater.from(ctx)

        // 1. Check Islamic Events from EventsRepository
        val dayEvents = events.filter { it.month == month && it.day == selectedDay }
        for (e in dayEvents) {
            val row = inflater.inflate(R.layout.item_event, selectedDateEventsBox, false)
            row.findViewById<TextView>(R.id.event_title).text = EventsRepository.localName(ctx, e)
            row.findViewById<TextView>(R.id.event_sub).text = getString(
                R.string.cal_event_sub_detail, hijriStr, gregStr
            )
            val badge = row.findViewById<TextView>(R.id.event_days)
            badge.text = getString(R.string.cal_event_type_main)
            badge.visibility = View.VISIBLE
            selectedDateEventsBox.addView(row)
        }

        // 2. Check Ayyamul Bidh
        if (selectedDay in 13..15) {
            val row = inflater.inflate(R.layout.item_event, selectedDateEventsBox, false)
            row.findViewById<TextView>(R.id.event_title).text = getString(R.string.cal_ayyamul_bidh_title)
            row.findViewById<TextView>(R.id.event_sub).text = getString(R.string.cal_ayyamul_bidh_sub, selectedDay)
            val badge = row.findViewById<TextView>(R.id.event_days)
            badge.text = getString(R.string.cal_sunnah_fasting)
            badge.visibility = View.VISIBLE
            selectedDateEventsBox.addView(row)
        }

        // 3. Check Monday / Thursday Fasting (Senin / Kamis) or Ramadan Fasting
        if (month != 9) {
            if (dow == Calendar.MONDAY) {
                val row = inflater.inflate(R.layout.item_event, selectedDateEventsBox, false)
                row.findViewById<TextView>(R.id.event_title).text = getString(R.string.cal_fasting_monday_title)
                row.findViewById<TextView>(R.id.event_sub).text = getString(R.string.cal_fasting_monday_sub)
                val badge = row.findViewById<TextView>(R.id.event_days)
                badge.text = getString(R.string.cal_sunnah_fasting)
                badge.visibility = View.VISIBLE
                selectedDateEventsBox.addView(row)
            } else if (dow == Calendar.THURSDAY) {
                val row = inflater.inflate(R.layout.item_event, selectedDateEventsBox, false)
                row.findViewById<TextView>(R.id.event_title).text = getString(R.string.cal_fasting_thursday_title)
                row.findViewById<TextView>(R.id.event_sub).text = getString(R.string.cal_fasting_thursday_sub)
                val badge = row.findViewById<TextView>(R.id.event_days)
                badge.text = getString(R.string.cal_sunnah_fasting)
                badge.visibility = View.VISIBLE
                selectedDateEventsBox.addView(row)
            }
        } else {
            val row = inflater.inflate(R.layout.item_event, selectedDateEventsBox, false)
            row.findViewById<TextView>(R.id.event_title).text = getString(R.string.cal_ramadan_title)
            row.findViewById<TextView>(R.id.event_sub).text = getString(R.string.cal_ramadan_sub, selectedDay)
            val badge = row.findViewById<TextView>(R.id.event_days)
            badge.text = getString(R.string.cal_wajib_fasting)
            badge.visibility = View.VISIBLE
            selectedDateEventsBox.addView(row)
        }

        // 4. Friday (Jumat)
        if (dow == Calendar.FRIDAY && dayEvents.isEmpty()) {
            val row = inflater.inflate(R.layout.item_event, selectedDateEventsBox, false)
            row.findViewById<TextView>(R.id.event_title).text = getString(R.string.cal_jumat_title)
            row.findViewById<TextView>(R.id.event_sub).text = getString(R.string.cal_jumat_sub)
            val badge = row.findViewById<TextView>(R.id.event_days)
            badge.text = getString(R.string.cal_virtue_day)
            badge.visibility = View.VISIBLE
            selectedDateEventsBox.addView(row)
        }

        // 5. If no events were added, show an empty state card
        if (selectedDateEventsBox.childCount == 0) {
            val row = inflater.inflate(R.layout.item_event, selectedDateEventsBox, false)
            row.findViewById<TextView>(R.id.event_title).text = getString(R.string.cal_no_event_title)
            row.findViewById<TextView>(R.id.event_sub).text = "$hijriStr · $gregStr"
            row.findViewById<TextView>(R.id.event_days).visibility = View.GONE
            selectedDateEventsBox.addView(row)
        }
    }

    private fun renderUpcoming() {
        val ctx = context ?: return
        eventsBox.removeAllViews()
        val now = System.currentTimeMillis()
        val inflater = LayoutInflater.from(ctx)
        val fmt = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
        for (u in EventsRepository.upcoming(events, now, 4)) {
            val row = inflater.inflate(R.layout.item_event, eventsBox, false)
            row.findViewById<TextView>(R.id.event_title).text = EventsRepository.localName(ctx, u.event)
            row.findViewById<TextView>(R.id.event_sub).text = getString(
                R.string.cal_event_sub, u.event.day, Hijri.monthName(ctx, u.event.month), u.hijriYear,
                fmt.format(u.atMillis)
            )
            val badge = row.findViewById<TextView>(R.id.event_days)
            badge.visibility = View.VISIBLE
            badge.text = when (u.daysAway) {
                0 -> getString(R.string.cal_today)
                1 -> getString(R.string.cal_tomorrow)
                else -> getString(R.string.cal_in_days, u.daysAway)
            }
            eventsBox.addView(row)
        }
    }
}
