package org.mhs.deenlypro.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R
import java.util.Locale

object LocationHelper {

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Blocking: call from a background thread (reverse geocoding may touch the network).
     * Order: device location (if enabled + allowed) -> last device location -> saved city -> default.
     */
    fun resolve(ctx: Context): Place {
        val prefs = Prefs(ctx)
        if (prefs.autoLocation) {
            if (hasPermission(ctx)) {
                val loc = lastKnown(ctx)
                if (loc != null) {
                    val old = prefs.lastAutoPlace()
                    val moved = old == null || distanceKm(old.lat, old.lng, loc.latitude, loc.longitude) > 5.0
                    val name = if (moved) geocodeName(ctx, loc) else old!!.name
                    val place = Place(name, loc.latitude, loc.longitude)
                    prefs.saveAutoPlace(place)
                    return place
                }
            }
            prefs.lastAutoPlace()?.let { return it }
        }
        return prefs.savedPlace() ?: Cities.DEFAULT
    }

    /** No I/O besides preferences: the place the app is currently using, from stored values only. */
    fun resolveCached(ctx: Context): Place {
        val prefs = Prefs(ctx)
        if (prefs.autoLocation) prefs.lastAutoPlace()?.let { return it }
        return prefs.savedPlace() ?: Cities.DEFAULT
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(ctx: Context): Location? {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        var best: Location? = null
        for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)) {
            try {
                val l = lm.getLastKnownLocation(provider) ?: continue
                if (best == null || l.time > best.time) best = l
            } catch (_: Exception) {
                // provider unavailable or permission revoked
            }
        }
        return best
    }

    @Suppress("DEPRECATION")
    private fun geocodeName(ctx: Context, loc: Location): String {
        try {
            if (Geocoder.isPresent()) {
                val list = Geocoder(ctx, Locale("id", "ID")).getFromLocation(loc.latitude, loc.longitude, 1)
                val a = list?.firstOrNull()
                val name = a?.locality ?: a?.subAdminArea ?: a?.adminArea
                if (!name.isNullOrBlank()) return name
            }
        } catch (_: Exception) {
            // offline or no geocoder backend
        }
        return ctx.getString(R.string.location_current)
    }

    private fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val out = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, out)
        return out[0] / 1000.0
    }
}
