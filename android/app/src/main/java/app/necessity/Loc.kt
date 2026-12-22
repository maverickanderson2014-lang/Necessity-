package app.necessity

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.WindowManager

/** Phone GPS + compass, sent to the web app as window.__necLoc / window.__necHead. */
class Loc(private val act: MainActivity) : LocationListener, SensorEventListener {
    private val lm = act.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val sm = act.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    var wanted = false
        private set
    private var running = false
    private var decl = 0f
    private var lastHead = -999f
    private var lastHeadAt = 0L
    private val rot = FloatArray(9)
    private val rot2 = FloatArray(9)
    private val ori = FloatArray(3)

    fun start() { wanted = true; resume() }
    fun stop() { wanted = false; pause() }

    fun resume() {
        if (!wanted || running) return
        if (act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            act.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        running = true
        try {
            var best: Location? = null
            for (p in lm.getProviders(true)) {
                val l = try { lm.getLastKnownLocation(p) } catch (e: SecurityException) { null } ?: continue
                if (best == null || l.time > best.time) best = l
            }
            best?.let { if (System.currentTimeMillis() - it.time < 120000) onLocationChanged(it) }
            if (Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER)) {
                val req = LocationRequest.Builder(1000L)
                    .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                    .setMinUpdateIntervalMillis(500L)
                    .setMinUpdateDistanceMeters(0f)
                    .build()
                lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, req, act.mainExecutor, this)
            } else {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 0f, this, Looper.getMainLooper())
            }
        } catch (e: SecurityException) {
            running = false
        } catch (e: Exception) { }
        val rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        if (rv != null) sm.registerListener(this, rv, SensorManager.SENSOR_DELAY_GAME)
    }

    fun pause() {
        if (!running) return
        running = false
        try { lm.removeUpdates(this) } catch (e: Exception) { }
        try { sm.unregisterListener(this) } catch (e: Exception) { }
    }

    override fun onLocationChanged(l: Location) {
        decl = try {
            GeomagneticField(l.latitude.toFloat(), l.longitude.toFloat(), l.altitude.toFloat(), System.currentTimeMillis()).declination
        } catch (e: Exception) { decl }
        val hasHd = l.hasBearing() && l.hasSpeed() && l.speed > 1f
        val acc = if (l.hasAccuracy()) l.accuracy.toDouble() else 50.0
        val spd = if (l.hasSpeed()) l.speed.toDouble() else -1.0
        act.js("window.__necLoc&&window.__necLoc(${l.latitude},${l.longitude},$acc,${if (hasHd) l.bearing else 0f},$spd,$hasHd)")
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rot, e.values)
        @Suppress("DEPRECATION")
        val r = (act.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
        when (r) {
            Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, rot2)
            Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, rot2)
            Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, rot2)
            else -> System.arraycopy(rot, 0, rot2, 0, 9)
        }
        SensorManager.getOrientation(rot2, ori)
        var deg = Math.toDegrees(ori[0].toDouble()).toFloat() + decl
        deg = ((deg % 360f) + 360f) % 360f
        val now = SystemClock.elapsedRealtime()
        var diff = Math.abs(deg - lastHead); if (diff > 180f) diff = 360f - diff
        if (now - lastHeadAt < 66 || diff < 0.8f) return
        lastHead = deg; lastHeadAt = now
        act.js("window.__necHead&&window.__necHead($deg)")
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
