package org.mhs.deenlypro.ui

import android.content.Context
import android.graphics.Color
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.util.Haptics
import org.mhs.deenlypro.util.QiblaUtil
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Compass that points to the Kaaba. Besides the heading it watches the magnetometer's calibration
 * accuracy and field strength: when the compass is uncalibrated or disturbed it never claims
 * "facing the qibla" and asks the user to calibrate.
 */
class QiblaActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var compass: QiblaCompassView
    private lateinit var status: TextView
    private lateinit var hint: TextView
    private lateinit var accuracyChip: TextView
    private lateinit var overlay: View
    private lateinit var calibCard: View
    private lateinit var calibTitle: TextView
    private lateinit var calibStatus: TextView
    private lateinit var sensorManager: SensorManager
    private var rotSensor: Sensor? = null
    private var magSensor: Sensor? = null
    private var declination = 0f
    private var bearing = 0f

    private val rot = FloatArray(9)
    private val remapped = FloatArray(9)
    private val orient = FloatArray(3)

    // Calibration state.
    private val handler = Handler(Looper.getMainLooper())
    private var magAcc = -1
    private var rotAcc = -1
    private var fieldUt = -1f
    private var lastKey = Int.MIN_VALUE
    private var lowAccuracy = false
    private var calibShown = false
    private var calibDismissed = false
    private var calibPending = false
    private val showCalibRunnable = Runnable { calibPending = false; if (!calibDismissed) showCalibration() }
    private lateinit var backCallback: OnBackPressedCallback

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.slide_in_up, R.anim.stay_still)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.stay_still, R.anim.slide_out_down)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_up, R.anim.stay_still)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_qibla)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false

        findViewById<View>(R.id.topbar).applyTopInset()
        findViewById<View>(R.id.info).applyBottomInset()
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        compass = findViewById(R.id.compass)
        status = findViewById(R.id.qibla_status)
        hint = findViewById(R.id.qibla_hint)
        accuracyChip = findViewById(R.id.qibla_accuracy)
        overlay = findViewById(R.id.calib_overlay)
        calibCard = findViewById(R.id.calib_card)
        calibTitle = findViewById(R.id.calib_title)
        calibStatus = findViewById(R.id.calib_status)

        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = skipCalibration()
        }
        onBackPressedDispatcher.addCallback(this, backCallback)
        findViewById<View>(R.id.calib_skip).setOnClickListener { skipCalibration() }
        accuracyChip.setOnClickListener { calibDismissed = false; showCalibration() }

        val place = LocationHelper.resolveCached(this)
        bearing = QiblaUtil.bearing(place.lat, place.lng).toFloat()
        declination = GeomagneticField(place.lat.toFloat(), place.lng.toFloat(), 0f, System.currentTimeMillis()).declination
        compass.setQibla(bearing)

        findViewById<TextView>(R.id.qibla_bearing).text = getString(R.string.qibla_bearing, bearing.roundToInt())
        findViewById<TextView>(R.id.qibla_place).text = getString(R.string.qibla_place, place.name)
        val km = NumberFormat.getIntegerInstance(Locale("id", "ID")).format(QiblaUtil.distanceKm(place.lat, place.lng).roundToInt())
        findViewById<TextView>(R.id.qibla_distance).text = getString(R.string.qibla_distance, km)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotSensor == null) {
            accuracyChip.visibility = View.GONE
            status.text = getString(R.string.qibla_no_sensor_title)
            hint.text = getString(R.string.qibla_no_sensor, bearing.roundToInt())
        } else {
            status.text = getString(R.string.qibla_searching)
            hint.text = getString(R.string.qibla_hint_turn)
            renderChip(-1, false)
            compass.onDelta = { d ->
                if (!lowAccuracy && abs(d) >= 3f) {
                    val n = abs(d).roundToInt()
                    status.text = getString(if (d > 0) R.string.qibla_turn_right else R.string.qibla_turn_left, n)
                }
            }
            compass.onPortalChanged = { open ->
                if (open) {
                    hint.text = getString(R.string.qibla_locked)
                    Haptics.portal(this)
                }
            }
            compass.onAlignedChanged = { aligned ->
                if (aligned) {
                    status.text = getString(R.string.qibla_aligned)
                    hint.text = getString(R.string.qibla_hint_aligned)
                    Haptics.success(this)
                } else if (!lowAccuracy) {
                    hint.text = getString(R.string.qibla_hint_turn)
                }
            }
        }

        if (savedInstanceState == null) {
            compass.playIntro()
            findViewById<View>(R.id.info).apply {
                alpha = 0f
                translationY = context.dpf(24f)
                animate().alpha(1f).translationY(0f).setStartDelay(250).setDuration(500).start()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Calibration lives in the system, not in this app: it can be lost once the app is closed, so every
        // time this screen opens we start from "unknown" and check again.
        magAcc = -1; rotAcc = -1; fieldUt = -1f; lastKey = Int.MIN_VALUE
        rotSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        handler.removeCallbacks(showCalibRunnable)
        calibPending = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val v = event.values
                val strength = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                fieldUt = if (fieldUt < 0f) strength else fieldUt * 0.9f + strength * 0.1f
                magAcc = event.accuracy
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                rotAcc = event.accuracy
                SensorManager.getRotationMatrixFromVector(rot, event.values)
                // Phone held upright: remap so azimuth still means "where the top of the phone points".
                val matrix = if (abs(rot[8]) < 0.5f) {
                    SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                    remapped
                } else rot
                SensorManager.getOrientation(matrix, orient)
                val azimuth = Math.toDegrees(orient[0].toDouble()).toFloat()
                compass.setHeading((azimuth + declination + 360f) % 360f)
            }
        }
        checkAccuracy()
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {
        when (s?.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> magAcc = accuracy
            Sensor.TYPE_ROTATION_VECTOR -> rotAcc = accuracy
        }
        checkAccuracy()
    }

    /** Magnetometer accuracy is the real calibration signal; fall back to the rotation vector's if there is none. */
    private fun accuracyLevel(): Int = if (magSensor != null && magAcc >= 0) magAcc else rotAcc

    private fun interference(): Boolean = fieldUt > 0f && (fieldUt < 20f || fieldUt > 75f)

    private fun checkAccuracy() {
        val level = accuracyLevel()
        val disturbed = interference()
        val key = level * 10 + if (disturbed) 1 else 0
        if (key == lastKey) return
        lastKey = key
        applyAccuracy(level, disturbed)
    }

    private fun applyAccuracy(level: Int, disturbed: Boolean) {
        val low = level in 0..SensorManager.SENSOR_STATUS_ACCURACY_LOW
        lowAccuracy = low || disturbed
        compass.alignEnabled = !lowAccuracy
        renderChip(level, disturbed)
        calibStatus.text = getString(R.string.calib_status, accuracyName(level))

        if (lowAccuracy) {
            status.text = getString(R.string.qibla_low_accuracy)
            hint.text = getString(if (disturbed && !low) R.string.qibla_interference else R.string.qibla_calibrate)
        } else if (status.text == getString(R.string.qibla_low_accuracy)) {
            status.text = getString(R.string.qibla_searching)
            hint.text = getString(R.string.qibla_hint_turn)
        }

        if (low) {
            // Wait briefly: sensors often report "unreliable" for the first moments even when they are fine.
            if (!calibShown && !calibDismissed && !calibPending) {
                calibPending = true
                handler.postDelayed(showCalibRunnable, 1200)
            }
        } else {
            handler.removeCallbacks(showCalibRunnable)
            calibPending = false
            if (calibShown && level >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) finishCalibration()
        }
    }

    private fun accuracyName(level: Int): String = getString(
        when {
            level < 0 -> R.string.acc_checking
            level >= SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.acc_high
            level == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.acc_medium
            else -> R.string.acc_low
        }
    )

    private fun renderChip(level: Int, disturbed: Boolean) {
        val (label, color) = when {
            disturbed -> getString(R.string.acc_interference) to Color.parseColor("#FF8A65")
            level < 0 -> getString(R.string.acc_checking) to Color.parseColor("#B0BEC5")
            level >= SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> accuracyName(level) to Color.parseColor("#7BD88F")
            level == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> accuracyName(level) to Color.parseColor("#E8C27A")
            else -> accuracyName(level) to Color.parseColor("#FF8A65")
        }
        val full = "● " + getString(R.string.qibla_accuracy_label, label)
        accuracyChip.text = SpannableString(full).apply {
            setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun showCalibration() {
        if (calibShown) return
        calibShown = true
        backCallback.isEnabled = true
        calibTitle.text = getString(R.string.calib_title)
        calibStatus.text = getString(R.string.calib_status, accuracyName(accuracyLevel()))
        overlay.alpha = 0f
        overlay.visibility = View.VISIBLE
        calibCard.scaleX = 0.88f
        calibCard.scaleY = 0.88f
        overlay.animate().alpha(1f).setDuration(220).start()
        calibCard.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(1.8f)).start()
    }

    private fun hideCalibration() {
        if (!calibShown) return
        calibShown = false
        backCallback.isEnabled = false
        overlay.animate().alpha(0f).setDuration(220).withEndAction { overlay.visibility = View.GONE }.start()
    }

    private fun finishCalibration() {
        calibTitle.text = getString(R.string.calib_done)
        Haptics.success(this)
        handler.postDelayed({ hideCalibration() }, 800)
    }

    private fun skipCalibration() {
        calibDismissed = true
        hideCalibration()
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < 34) overridePendingTransition(R.anim.stay_still, R.anim.slide_out_down)
    }
}
