package com.glyphtv.launcher.data

import android.content.Context
import android.content.SharedPreferences

enum class IconStyle(val label: String) {
    MONOCHROME("NOTHING MONOKROM"),
    COLOR("ORİJİNAL RENKLİ"),
    ACCENT_ON_FOCUS("ODAKTA RENKLİ");

    fun next(): IconStyle = entries[(ordinal + 1) % entries.size]
    fun prev(): IconStyle = entries[(ordinal - 1 + entries.size) % entries.size]
}

enum class ThemeMode(val label: String) {
    OLED("SAF OLED #000"),
    CARBON("MAT KARBON"),
    LIGHT("NOTHING AÇIK");

    fun next(): ThemeMode = entries[(ordinal + 1) % entries.size]
}

enum class WeatherLocationMode(val label: String) {
    MANUAL("ELLE SEÇİLEN ŞEHİR"),
    AUTO_WIFI_IP("OTOMATİK (WI-FI IP)");

    fun toggle(): WeatherLocationMode = if (this == MANUAL) AUTO_WIFI_IP else MANUAL
}

data class CityOption(
    val name: String,
    val lat: Double,
    val lon: Double,
    val detail: String = ""
)

class LauncherPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("glyph_tv_prefs", Context.MODE_PRIVATE)

    var iconStyle: IconStyle
        get() = IconStyle.entries.getOrElse(prefs.getInt(KEY_ICON_STYLE, 0)) { IconStyle.MONOCHROME }
        set(value) = prefs.edit().putInt(KEY_ICON_STYLE, value.ordinal).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME_MODE, 0)) { ThemeMode.OLED }
        set(value) = prefs.edit().putInt(KEY_THEME_MODE, value.ordinal).apply()

    var use12hClock: Boolean
        get() = prefs.getBoolean(KEY_USE_12H, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_12H, value).apply()

    var ledBrightness: Float
        get() = prefs.getFloat(KEY_LED_BRIGHTNESS, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_LED_BRIGHTNESS, value.coerceIn(0.5f, 1.0f)).apply()

    var showSideloadedApps: Boolean
        get() = prefs.getBoolean(KEY_SHOW_SIDELOADED, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_SIDELOADED, value).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUND, value).apply()

    var weatherLocationMode: WeatherLocationMode
        get() = WeatherLocationMode.entries.getOrElse(prefs.getInt(KEY_WEATHER_MODE, WeatherLocationMode.AUTO_WIFI_IP.ordinal)) { WeatherLocationMode.AUTO_WIFI_IP }
        set(value) = prefs.edit().putInt(KEY_WEATHER_MODE, value.ordinal).apply()

    var cityName: String
        get() = prefs.getString(KEY_CITY_NAME, DEFAULT_CITY.name) ?: DEFAULT_CITY.name
        set(value) = prefs.edit().putString(KEY_CITY_NAME, value).apply()

    var cityLat: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_CITY_LAT, java.lang.Double.doubleToRawLongBits(DEFAULT_CITY.lat))
        )
        set(value) = prefs.edit().putLong(KEY_CITY_LAT, java.lang.Double.doubleToRawLongBits(value)).apply()

    var cityLon: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_CITY_LON, java.lang.Double.doubleToRawLongBits(DEFAULT_CITY.lon))
        )
        set(value) = prefs.edit().putLong(KEY_CITY_LON, java.lang.Double.doubleToRawLongBits(value)).apply()

    fun setCity(city: CityOption) {
        prefs.edit()
            .putString(KEY_CITY_NAME, city.name)
            .putLong(KEY_CITY_LAT, java.lang.Double.doubleToRawLongBits(city.lat))
            .putLong(KEY_CITY_LON, java.lang.Double.doubleToRawLongBits(city.lon))
            .apply()
    }

    var hasSeededPins: Boolean
        get() = prefs.getBoolean(KEY_SEEDED_PINS, false)
        set(value) = prefs.edit().putBoolean(KEY_SEEDED_PINS, value).apply()

    fun getPinnedPackages(): List<String> {
        val raw = prefs.getString(KEY_PINNED, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("|").filter { it.isNotBlank() }
    }

    fun setPinnedPackages(packages: List<String>) {
        prefs.edit().putString(KEY_PINNED, packages.distinct().joinToString("|")).apply()
    }

    fun getHiddenPackages(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN, emptySet())?.toSet() ?: emptySet()
    }

    fun setHiddenPackages(packages: Set<String>) {
        prefs.edit().putStringSet(KEY_HIDDEN, packages).apply()
    }

    fun stepBrightness(delta: Int): Float {
        val steps = listOf(0.65f, 0.85f, 1.0f)
        val idx = steps.indexOfFirst { kotlin.math.abs(it - ledBrightness) < 0.05f }.let {
            if (it == -1) 2 else it
        }
        val next = steps[(idx + delta + steps.size) % steps.size]
        ledBrightness = next
        return next
    }

    companion object {
        val DEFAULT_CITY = CityOption("BOLU · DÖRTDİVAN", 40.7192, 32.0628, "Bolu, Türkiye")

        val PRESET_CITIES = listOf(
            DEFAULT_CITY,
            CityOption("BOLU MERKEZ", 40.7350, 31.6061, "Bolu, Türkiye"),
            CityOption("GEREDE", 40.7997, 32.1983, "Bolu, Türkiye"),
            CityOption("İSTANBUL", 41.0082, 28.9784, "İstanbul, Türkiye"),
            CityOption("ANKARA", 39.9334, 32.8597, "Ankara, Türkiye"),
            CityOption("İZMİR", 38.4237, 27.1428, "İzmir, Türkiye"),
            CityOption("ANTALYA", 36.8969, 30.7133, "Antalya, Türkiye"),
            CityOption("BURSA", 40.1885, 29.0610, "Bursa, Türkiye"),
            CityOption("ESKİŞEHİR", 39.7767, 30.5206, "Eskişehir, Türkiye"),
            CityOption("TRABZON", 41.0027, 39.7168, "Trabzon, Türkiye")
        )

        private const val KEY_ICON_STYLE = "icon_style"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_USE_12H = "use_12h"
        private const val KEY_LED_BRIGHTNESS = "led_brightness"
        private const val KEY_SHOW_SIDELOADED = "show_sideloaded"
        private const val KEY_SOUND = "sound_enabled"
        private const val KEY_WEATHER_MODE = "weather_mode"
        private const val KEY_CITY_NAME = "city_name"
        private const val KEY_CITY_LAT = "city_lat"
        private const val KEY_CITY_LON = "city_lon"
        private const val KEY_PINNED = "pinned_pkgs"
        private const val KEY_HIDDEN = "hidden_pkgs"
        private const val KEY_SEEDED_PINS = "seeded_pins"
    }
}
