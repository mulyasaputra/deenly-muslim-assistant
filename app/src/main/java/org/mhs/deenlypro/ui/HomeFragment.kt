package org.mhs.deenlypro.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.DayTimes
import org.mhs.deenlypro.data.EventsRepository
import org.mhs.deenlypro.data.Hijri
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.data.Place
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.data.PrayerRepository
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.data.SurahData
import org.mhs.deenlypro.reminder.ReminderScheduler
import org.mhs.deenlypro.util.Bg
import org.mhs.deenlypro.util.TimeUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class HomeFragment : Fragment(R.layout.fragment_home) {

    private var today: DayTimes? = null
    private var tomorrow: DayTimes? = null
    private var lastNext: Prayer? = null
    private var requestedLocation = false

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, 15_000)
        }
    }

    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    private val stripViews = HashMap<Prayer, View>()

    private lateinit var hero: View
    private lateinit var locationText: TextView
    private lateinit var gregDate: TextView
    private lateinit var hijriDate: TextView
    private lateinit var sunArc: SunArcView
    private lateinit var nextLabel: TextView
    private lateinit var nextTime: TextView
    private lateinit var nextCountdown: TextView
    private lateinit var sunriseLabel: TextView
    private lateinit var maghribLabel: TextView
    private lateinit var strip: LinearLayout
    private lateinit var statusBox: View
    private lateinit var statusText: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupQiblaFab(view)
        setupHeroOrnaments(view)
        hero = view.findViewById(R.id.hero)
        locationText = view.findViewById(R.id.location_text)
        gregDate = view.findViewById(R.id.greg_date)
        hijriDate = view.findViewById(R.id.hijri_date)
        sunArc = view.findViewById(R.id.sun_arc)
        nextLabel = view.findViewById(R.id.next_label)
        nextTime = view.findViewById(R.id.next_time)
        nextCountdown = view.findViewById(R.id.next_countdown)
        sunriseLabel = view.findViewById(R.id.sunrise_label)
        maghribLabel = view.findViewById(R.id.maghrib_label)
        strip = view.findViewById(R.id.strip)
        statusBox = view.findViewById(R.id.status_box)
        statusText = view.findViewById(R.id.status_text)

        hero.applyTopInset()

        val main = activity as? MainActivity
        val openSettings = View.OnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
        view.findViewById<View>(R.id.btn_settings).setOnClickListener(openSettings)
        view.findViewById<View>(R.id.location_pill).setOnClickListener(openSettings)
        view.findViewById<View>(R.id.btn_retry).setOnClickListener { refresh() }
        view.findViewById<View>(R.id.event_banner).setOnClickListener { main?.openTab(3) }
        view.findViewById<View>(R.id.card_continue).setOnClickListener {
            val prefs = Prefs(requireContext())
            val s = if (prefs.lastSurah == 0) 1 else prefs.lastSurah
            val a = if (prefs.lastSurah == 0) 1 else prefs.lastAyah
            startActivity(ReaderActivity.intent(requireContext(), s, a))
        }

        val inflater = LayoutInflater.from(requireContext())
        for (p in Prayer.main) {
            val item = inflater.inflate(R.layout.item_prayer, strip, false)
            item.findViewById<TextView>(R.id.prayer_name).setText(p.label)
            item.setOnClickListener { toggleReminder(p) }
            strip.addView(item)
            stripViews[p] = item
        }

        bindStatic()
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden) onShown()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (hidden) handler.removeCallbacks(ticker) else onShown()
    }

    private fun onShown() {
        bindStatic()
        refresh()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    /** Pieces that do not depend on the network. */
    private fun bindStatic() {
        val ctx = context ?: return
        gregDate.text = TimeUtil.longDate()
        hijriDate.text = Hijri.format(ctx, Hijri.fromMillis(System.currentTimeMillis()))
        bindContinue()
        bindFasting()
        bindDzikir()
        val prefs = Prefs(ctx)
        locationText.text = (prefs.lastAutoPlace()?.takeIf { prefs.autoLocation } ?: prefs.savedPlace())?.name
            ?: getString(R.string.location_current)
    }

    private fun refresh() {
        val ctx = context?.applicationContext ?: return
        if (!isAdded) return
        val prefs = Prefs(ctx)
        if (prefs.autoLocation && !LocationHelper.hasPermission(ctx) && !requestedLocation) {
            requestedLocation = true
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            return
        }
        if (today == null) {
            statusBox.visibility = View.VISIBLE
            statusText.setText(R.string.home_loading)
        }
        Bg.load({
            val place = LocationHelper.resolve(ctx)
            val t = PrayerRepository.getDay(ctx, place, TimeUtil.dateString(0))
            val tm = try {
                PrayerRepository.getDay(ctx, place, TimeUtil.dateString(1))
            } catch (_: Exception) {
                null
            }
            Triple(place, t, tm)
        }) { res, err ->
            if (view == null || !isAdded) return@load
            if (res == null || err != null) {
                if (today == null) {
                    statusBox.visibility = View.VISIBLE
                    statusText.setText(R.string.home_load_error)
                }
                return@load
            }
            bindTimes(res.first, res.second, res.third)
            Bg.io { ReminderScheduler.scheduleAll(ctx) }
        }
        loadEvent()
        Bg.load({ Hijri.todayFromApi(ctx) }) { h, _ ->
            if (h != null && view != null && isAdded) hijriDate.text = Hijri.format(requireContext(), h)
        }
    }

    private fun bindTimes(place: Place, t: DayTimes, tm: DayTimes?) {
        today = t
        tomorrow = tm
        statusBox.visibility = View.GONE
        locationText.text = place.name
        val ctx = requireContext()
        sunriseLabel.text = getString(R.string.home_sunrise_label, TimeUtil.display(ctx, t.clock(Prayer.SUNRISE)))
        maghribLabel.text = getString(R.string.home_maghrib_label, TimeUtil.display(ctx, t.clock(Prayer.MAGHRIB)))
        for (p in Prayer.main) {
            stripViews[p]?.findViewById<TextView>(R.id.prayer_time)?.text = TimeUtil.display(ctx, t.clock(p))
        }
        lastNext = null
        tick()
        bindFasting()
        bindDzikir()
        bindExtras()
    }

    /** Sunrise, Duha and Tahajud cards (all derived from the cached prayer times). */
    private fun bindExtras() {
        val v = view ?: return
        val t = today ?: return
        val ctx = context ?: return
        val now = System.currentTimeMillis()
        val day = 24 * 3_600_000L
        fun show(ms: Long) = TimeUtil.display(ctx, TimeUtil.clock(ms))

        v.findViewById<TextView>(R.id.more_sunrise_time).text = TimeUtil.display(ctx, t.clock(Prayer.SUNRISE))

        val duhaStart = t.millis(Prayer.SUNRISE) + 20 * 60_000L
        val duhaEnd = t.millis(Prayer.DHUHR) - 10 * 60_000L
        v.findViewById<TextView>(R.id.duha_range).text = getString(R.string.home_range, show(duhaStart), show(duhaEnd))
        v.findViewById<TextView>(R.id.duha_sub).setText(
            if (now in duhaStart..duhaEnd) R.string.home_active_now else R.string.home_duha_sub
        )

        val maghrib = t.millis(Prayer.MAGHRIB)
        val fajr = t.millis(Prayer.FAJR)
        val nightStart: Long
        val nextFajr: Long
        if (now < fajr) {
            nightStart = maghrib - day
            nextFajr = fajr
        } else {
            nightStart = maghrib
            nextFajr = tomorrow?.millis(Prayer.FAJR) ?: (fajr + day)
        }
        val lastThirdStart = nextFajr - (nextFajr - nightStart) / 3
        v.findViewById<TextView>(R.id.tahajud_range).text =
            getString(R.string.home_range, show(lastThirdStart), show(nextFajr))
        v.findViewById<TextView>(R.id.tahajud_sub).setText(
            if (now in lastThirdStart..nextFajr) R.string.home_active_now else R.string.home_tahajud_sub
        )
    }

    /** Shows the single nearest upcoming Islamic event if it is within about six weeks. */
    private fun loadEvent() {
        val app = context?.applicationContext ?: return
        Bg.load({
            val events = EventsRepository.load(app)
            EventsRepository.upcoming(events, System.currentTimeMillis(), 1).firstOrNull()
        }) { u, _ ->
            val v = view ?: return@load
            if (!isAdded) return@load
            val banner = v.findViewById<View>(R.id.event_banner)
            if (u == null || u.daysAway > 45) {
                banner.visibility = View.GONE
                return@load
            }
            val ctx = requireContext()
            val fmt = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
            v.findViewById<TextView>(R.id.event_title).text = EventsRepository.localName(ctx, u.event)
            v.findViewById<TextView>(R.id.event_sub).text = getString(
                R.string.cal_event_sub, u.event.day, Hijri.monthName(ctx, u.event.month), u.hijriYear,
                fmt.format(u.atMillis)
            )
            v.findViewById<TextView>(R.id.event_days).text = when (u.daysAway) {
                0 -> getString(R.string.cal_today)
                1 -> getString(R.string.cal_tomorrow)
                else -> getString(R.string.cal_in_days, u.daysAway)
            }
            banner.visibility = View.VISIBLE
        }
    }

    private fun tick() {
        val t = today ?: return
        if (view == null || !isAdded) return
        val now = System.currentTimeMillis()
        if (t.date != TimeUtil.dateString(0)) {
            today = null
            refresh()
            return
        }
        val next = PrayerRepository.nextPrayer(t, tomorrow, now) ?: return
        nextLabel.text = getString(R.string.home_next_prayer, getString(next.prayer.label))
        nextTime.text = TimeUtil.styled(requireContext(), TimeUtil.clock(next.atMillis))
        val minutes = ((next.atMillis - now) / 60_000L).toInt()
        nextCountdown.text = when {
            minutes >= 60 -> getString(R.string.home_countdown_hm, minutes / 60, minutes % 60)
            minutes >= 1 -> getString(R.string.home_countdown_m, minutes)
            else -> getString(R.string.home_countdown_soon)
        }

        val sunrise = t.millis(Prayer.SUNRISE)
        val maghrib = t.millis(Prayer.MAGHRIB)
        if (now in sunrise..maghrib) {
            sunArc.showSun = true
            sunArc.progress = (now - sunrise).toFloat() / (maghrib - sunrise).toFloat()
        } else {
            sunArc.showSun = false
            sunArc.progress = if (now < sunrise) 0f else 1f
        }

        if (next.prayer != lastNext) {
            lastNext = next.prayer
            bindStrip(next.prayer)
            bindExtras()
        }
    }

    private fun bindStrip(next: Prayer) {
        val ctx = context ?: return
        val prefs = Prefs(ctx)
        for (p in Prayer.main) {
            val v = stripViews[p] ?: continue
            val active = p == next
            val name = v.findViewById<TextView>(R.id.prayer_name)
            val time = v.findViewById<TextView>(R.id.prayer_time)
            v.setBackgroundResource(if (active) R.drawable.bg_prayer_active else 0)
            name.setTextColor(ContextCompat.getColor(ctx, if (active) R.color.on_dark_muted else R.color.muted))
            time.setTextColor(ContextCompat.getColor(ctx, if (active) R.color.on_dark else R.color.ink))
            v.findViewById<View>(R.id.prayer_dot).visibility =
                if (prefs.reminderEnabled(p)) View.VISIBLE else View.INVISIBLE
            v.contentDescription = getString(
                if (prefs.reminderEnabled(p)) R.string.home_reminder_on else R.string.home_reminder_off,
                getString(p.label)
            ) + ", " + (today?.clock(p) ?: "")
        }
    }

    private fun toggleReminder(p: Prayer) {
        val ctx = context?.applicationContext ?: return
        val prefs = Prefs(ctx)
        val on = !prefs.reminderEnabled(p)
        prefs.setReminderEnabled(p, on)
        lastNext?.let { bindStrip(it) }
        Toast.makeText(
            ctx,
            getString(if (on) R.string.home_reminder_on else R.string.home_reminder_off, getString(p.label)),
            Toast.LENGTH_SHORT
        ).show()
        Bg.io { ReminderScheduler.scheduleAll(ctx) }
    }

    private fun bindContinue() {
        val v = view ?: return
        val prefs = Prefs(requireContext())
        val title = v.findViewById<TextView>(R.id.continue_title)
        val fill = v.findViewById<View>(R.id.continue_fill)
        val lp = fill.layoutParams as LinearLayout.LayoutParams
        if (prefs.lastSurah == 0) {
            title.setText(R.string.home_start_reading)
            lp.weight = 0f
        } else {
            val meta = SurahData.byNumber(prefs.lastSurah)
            title.text = getString(R.string.home_surah_ayah, meta.latin, prefs.lastAyah)
            lp.weight = (prefs.lastAyah * 100f / meta.ayahCount).coerceIn(0f, 100f)
        }
        fill.layoutParams = lp
    }

    private fun bindDzikir() {
        val v = view ?: return
        val t = today
        val morning = t == null || System.currentTimeMillis() < t.millis(Prayer.DHUHR)
        v.findViewById<TextView>(R.id.dzikir_title).setText(
            if (morning) R.string.home_dzikir_morning else R.string.home_dzikir_evening
        )
        v.findViewById<TextView>(R.id.dzikir_sub).setText(R.string.home_dzikir_sub)
        v.findViewById<View>(R.id.card_dzikir).setOnClickListener {
            (activity as? MainActivity)?.openDoa(if (morning) "morning" else "evening")
        }
    }

    private fun bindFasting() {
        val v = view ?: return
        val now = System.currentTimeMillis()
        val t = today
        var chosen = -1
        var dayName = 0
        for (d in 0..7) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, d)
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            if (dow != Calendar.MONDAY && dow != Calendar.THURSDAY) continue
            if (d == 0 && t != null && now > t.millis(Prayer.DHUHR)) continue
            chosen = d
            dayName = if (dow == Calendar.MONDAY) R.string.day_monday else R.string.day_thursday
            break
        }
        if (chosen < 0) return
        v.findViewById<TextView>(R.id.fasting_title).text = getString(R.string.home_fasting_title, getString(dayName))
        v.findViewById<TextView>(R.id.fasting_sub).text = when (chosen) {
            0 -> getString(R.string.home_fasting_sub_today)
            1 -> getString(R.string.home_fasting_sub_tomorrow)
            else -> getString(R.string.home_fasting_sub_days, chosen)
        }
        v.findViewById<View>(R.id.card_fasting).setOnClickListener { (activity as? MainActivity)?.openTab(3) }
    }

    /** Floating compass button: pops in with an overshoot, gives the needle a small wiggle, opens the qibla screen. */
    private fun setupQiblaFab(root: View) {
        val fab = root.findViewById<View>(R.id.fab_qibla)
        fab.scaleX = 0f
        fab.scaleY = 0f
        fab.animate().scaleX(1f).scaleY(1f).setStartDelay(350).setDuration(450)
            .setInterpolator(android.view.animation.OvershootInterpolator(2.2f))
            .withEndAction {
                fab.animate().rotation(-18f).setDuration(160).withEndAction {
                    fab.animate().rotation(14f).setDuration(200).withEndAction {
                        fab.animate().rotation(0f).setDuration(160).start()
                    }.start()
                }.start()
            }.start()
        fab.setOnClickListener {
            it.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).withEndAction {
                it.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                startActivity(Intent(requireContext(), QiblaActivity::class.java))
            }.start()
        }
    }

    private val ornAnims = ArrayList<android.animation.Animator>()

    private fun loop(a: android.animation.ObjectAnimator, ms: Long, delay: Long = 0L) {
        a.duration = ms
        a.startDelay = delay
        a.repeatMode = android.animation.ValueAnimator.REVERSE
        a.repeatCount = android.animation.ValueAnimator.INFINITE
        a.interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        ornAnims.add(a)
        a.start()
    }

    /** Drifting star pattern, twinkling stars and a gently floating crescent behind the hero. */
    private fun setupHeroOrnaments(root: View) {
        root.findViewById<StarPatternView>(R.id.hero_pattern).animated = true

        val stars = listOf(R.id.orn_star_1, R.id.orn_star_2, R.id.orn_star_3, R.id.orn_star_4)
        stars.forEachIndexed { i, id ->
            val v = root.findViewById<View>(id)
            v.alpha = 0.25f
            val ms = 1500L + i * 330L
            val delay = i * 400L
            loop(android.animation.ObjectAnimator.ofFloat(v, View.ALPHA, 0.25f, 0.95f), ms, delay)
            loop(android.animation.ObjectAnimator.ofFloat(v, View.SCALE_X, 0.8f, 1.15f), ms, delay)
            loop(android.animation.ObjectAnimator.ofFloat(v, View.SCALE_Y, 0.8f, 1.15f), ms, delay)
        }

        val moon = root.findViewById<View>(R.id.orn_crescent)
        loop(android.animation.ObjectAnimator.ofFloat(moon, View.TRANSLATION_Y, 0f, requireContext().dpf(6f)), 4200)
        loop(android.animation.ObjectAnimator.ofFloat(moon, View.ROTATION, -4f, 4f), 6000)
    }

    override fun onDestroyView() {
        ornAnims.forEach { it.cancel() }
        ornAnims.clear()
        super.onDestroyView()
    }
}
