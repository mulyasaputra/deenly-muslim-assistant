package org.mhs.deenlypro.ui

import android.content.Context
import android.content.res.Configuration
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.util.QiblaUtil
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Compass that points to the Kaaba. Opened from the floating button on the home screen. */
class QiblaActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var compass: QiblaCompassView
    private lateinit var status: TextView
    private lateinit var hint: TextView
    private lateinit var sensorManager: SensorManager
    private var sensor: Sensor? = null
    private var declination = 0f
    private var bearing = 0f

    private val rot = FloatArray(9)
    private val remapped = FloatArray(9)
    private val orient = FloatArray(3)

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

        val place = LocationHelper.resolveCached(this)
        bearing = QiblaUtil.bearing(place.lat, place.lng).toFloat()
        declination = GeomagneticField(place.lat.toFloat(), place.lng.toFloat(), 0f, System.currentTimeMillis()).declination
        compass.setQibla(bearing)

        findViewById<TextView>(R.id.qibla_bearing).text = getString(R.string.qibla_bearing, bearing.roundToInt())
        findViewById<TextView>(R.id.qibla_place).text = getString(R.string.qibla_place, place.name)
        val km = NumberFormat.getIntegerInstance(Locale("id", "ID")).format(QiblaUtil.distanceKm(place.lat, place.lng).roundToInt())
        findViewById<TextView>(R.id.qibla_distance).text = getString(R.string.qibla_distance, km)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        if (sensor == null) {
            status.text = getString(R.string.qibla_no_sensor_title)
            hint.text = getString(R.string.qibla_no_sensor, bearing.roundToInt())
        } else {
            status.text = getString(R.string.qibla_searching)
            hint.text = getString(R.string.qibla_hint_turn)
            compass.onDelta = { d ->
                if (abs(d) >= 3f) {
                    val n = abs(d).roundToInt()
                    status.text = getString(if (d > 0) R.string.qibla_turn_right else R.string.qibla_turn_left, n)
                }
            }
            compass.onAlignedChanged = { aligned ->
                if (aligned) {
                    status.text = getString(R.string.qibla_aligned)
                    hint.text = getString(R.string.qibla_hint_aligned)
                    compass.performHapticFeedback(HapticFeedbackConstants.CONFIRM.takeIf { Build.VERSION.SDK_INT >= 30 }
                        ?: HapticFeedbackConstants.LONG_PRESS)
                } else {
                    hint.text = getString(R.string.qibla_hint_turn)
                }
            }
        }

        if (savedInstanceState == null) {
            compass.playIntro()
            listOf(R.id.info).forEach { id ->
                findViewById<View>(id).apply {
                    alpha = 0f
                    translationY = context.dpf(24f)
                    animate().alpha(1f).translationY(0f).setStartDelay(250).setDuration(500).start()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        sensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rot, event.values)
        // Phone held upright (screen facing the user): remap so azimuth still means "where the top of the phone points".
        val matrix = if (abs(rot[8]) < 0.5f) {
            SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
            remapped
        } else rot
        SensorManager.getOrientation(matrix, orient)
        val azimuth = Math.toDegrees(orient[0].toDouble()).toFloat()
        compass.setHeading((azimuth + declination + 360f) % 360f)
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {
        if (accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
            hint.text = getString(R.string.qibla_calibrate)
        }
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < 34) overridePendingTransition(R.anim.stay_still, R.anim.slide_out_down)
    }
}
