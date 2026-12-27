package com.monika.assistant.ui
import android.os.Build
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.bluetooth.BluetoothManager

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.roundToInt

data class LiveDay(val label: String, val temp: Int, val code: Int)

data class LiveWeather(val temp: Int, val code: Int, val days: List<LiveDay>)

data class LiveEvent(
    val startMillis: Long,
    val endMillis: Long,
    val title: String,
    val allDay: Boolean
)

data class LiveMeetings(
    val events: List<LiveEvent>,
    val yesterdayMinutes: Int
) {
    val todayCount: Int
        get() = events.size

    val todayMinutes: Int
        get() = events.filterNot { it.allDay }
            .sumOf { ((it.endMillis - it.startMillis) / 60000L).toInt() }
}

data class LiveDevice(
    val batteryPercent: Int?,
    val network: String,
    val bluetoothOn: Boolean? = null,
    val connectedBluetooth: List<String> = emptyList()
)

data class LiveHomeState(
    val weather: LiveWeather?,
    val meetings: LiveMeetings?,
    val device: LiveDevice
)

object RealData {
    private const val DAY_MS = 86_400_000L

    fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Best last known location from any enabled provider. Null if permission or fix is missing. */
    fun lastKnownLocation(context: Context): Location? {
        if (!hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (provider in lm.getProviders(true)) {
            @Suppress("MissingPermission")
            val loc = lm.getLastKnownLocation(provider) ?: continue
            if (best == null || loc.time > best.time) best = loc
        }
        return best
    }

    /** Current weather and a 5-day max forecast from Open-Meteo (no API key). */
    fun fetchWeather(lat: Double, lon: Double): LiveWeather? {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code" +
            "&daily=weather_code,temperature_2m_max" +
            "&timezone=auto&forecast_days=5"
        val body = httpGet(url) ?: return null
        return try {
            val root = JSONObject(body)
            val current = root.getJSONObject("current")
            val daily = root.getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val maxes = daily.getJSONArray("temperature_2m_max")
            val days = (0 until dates.length()).map { i ->
                LiveDay(
                    label = LocalDate.parse(dates.getString(i)).dayOfWeek.name.take(3),
                    temp = maxes.getDouble(i).roundToInt(),
                    code = codes.getInt(i)
                )
            }
            LiveWeather(
                temp = current.getDouble("temperature_2m").roundToInt(),
                code = current.getInt("weather_code"),
                days = days
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Meetings for today and the total scheduled minutes for yesterday. Null without calendar permission. */
    fun loadMeetings(context: Context): LiveMeetings? {
        if (!hasPermission(context, Manifest.permission.READ_CALENDAR)) return null
        val startToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayEvents = queryEvents(context, startToday, startToday + DAY_MS)
        val yesterdayEvents = queryEvents(context, startToday - DAY_MS, startToday)
        val yesterdayMinutes = yesterdayEvents.filterNot { it.allDay }
            .sumOf { ((it.endMillis - it.startMillis) / 60000L).toInt() }
        return LiveMeetings(events = todayEvents, yesterdayMinutes = yesterdayMinutes)
    }

    private fun queryEvents(context: Context, fromMillis: Long, toMillis: Long): List<LiveEvent> {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(fromMillis.toString())
            .appendPath(toMillis.toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )
        val events = mutableListOf<LiveEvent>()
        try {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    events.add(
                        LiveEvent(
                            startMillis = cursor.getLong(1),
                            endMillis = cursor.getLong(2),
                            title = cursor.getString(0) ?: "(no title)",
                            allDay = cursor.getInt(3) == 1
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        }
        return events
    }

    /** Phone battery percent and the active network type. */
    fun deviceStatus(context: Context): LiveDevice {
        val battery = (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .takeIf { it in 0..100 }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = if (network == null) null else cm.getNetworkCapabilities(network)
        val label = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            else -> "Connected"
        }
        return LiveDevice(battery, label, bluetoothOn(context), connectedBluetoothNames(context))
    }

    /** Bluetooth on/off. Null when the system withholds it (permission not granted). */
    fun bluetoothOn(context: Context): Boolean? = try {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled
    } catch (e: SecurityException) {
        null
    }

    /** Names of the Bluetooth audio devices the phone is routing to (earbuds, headset, car, speaker). */
    fun connectedBluetoothNames(context: Context): List<String> {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
            .map { device ->
                device.productName?.toString()?.takeIf { name -> name.isNotBlank() } ?: "Bluetooth audio"
            }
            .distinct()
    }

    /** Runtime permissions the home screen asks for. Android 12+ needs its own Bluetooth grant. */
    fun permissionsToRequest(): Array<String> {
        val list = mutableListOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.READ_CALENDAR)
        list.add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) list.add(Manifest.permission.BLUETOOTH_CONNECT)
        return list.toTypedArray()
    }

    private fun httpGet(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}
