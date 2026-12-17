package com.glyphtv.launcher.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class WeatherCondition {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    RAIN,
    STORM,
    SNOW,
    NIGHT
}

data class DailyForecast(
    val dayLabelTr: String,
    val dateShortTr: String,
    val maxC: Int,
    val minC: Int,
    val precipProbPct: Int,
    val condition: WeatherCondition,
    val descriptionTr: String
)

data class WeatherState(
    val cityName: String,
    val temperatureC: Int,
    val feelsLikeC: Int,
    val humidityPct: Int,
    val windKmh: Int,
    val condition: WeatherCondition,
    val descriptionTr: String,
    val isLive: Boolean,
    val sourceBadge: String,
    val forecast: List<DailyForecast> = emptyList()
)

object WeatherService {

    private const val TIMEOUT_MS = 6000
    private val trLocale = Locale.forLanguageTag("tr-TR")
    private val trDays = arrayOf("", "PAZAR", "PAZARTESİ", "SALI", "ÇARŞAMBA", "PERŞEMBE", "CUMA", "CUMARTESİ")
    private val trMonthsShort = arrayOf("OCA", "ŞUB", "MAR", "NİS", "MAY", "HAZ", "TEM", "AĞU", "EYL", "EKİ", "KAS", "ARA")

    fun defaultOfflineState(cityName: String): WeatherState = WeatherState(
        cityName = cityName,
        temperatureC = 10,
        feelsLikeC = 8,
        humidityPct = 62,
        windKmh = 12,
        condition = WeatherCondition.PARTLY_CLOUDY,
        descriptionTr = "BAĞLANTI BEKLENİYOR",
        isLive = false,
        sourceBadge = "ÇEVRİMDIŞI",
        forecast = defaultOfflineForecast()
    )

    private fun defaultOfflineForecast(): List<DailyForecast> = listOf(
        DailyForecast("BUGÜN", "--", 11, 3, 20, WeatherCondition.PARTLY_CLOUDY, "PARÇALI BULUTLU"),
        DailyForecast("YARIN", "--", 9, 1, 55, WeatherCondition.RAIN, "YAĞIŞLI"),
        DailyForecast("3. GÜN", "--", 12, 2, 10, WeatherCondition.CLEAR, "AÇIK VE GÜNEŞLİ")
    )

    val demoCycleStates: List<WeatherState> = listOf(
        WeatherState("BOLU · DÖRTDİVAN", 14, 12, 64, 14, WeatherCondition.PARTLY_CLOUDY, "PARÇALI BULUTLU", false, "ÖNİZLEME", defaultOfflineForecast()),
        WeatherState("BOLU · DÖRTDİVAN", 22, 21, 40, 8, WeatherCondition.CLEAR, "AÇIK VE GÜNEŞLİ", false, "ÖNİZLEME", defaultOfflineForecast()),
        WeatherState("BOLU · DÖRTDİVAN", 9, 7, 84, 20, WeatherCondition.RAIN, "SAĞANAK YAĞIŞLI", false, "ÖNİZLEME", defaultOfflineForecast()),
        WeatherState("BOLU · DÖRTDİVAN", 11, 8, 88, 32, WeatherCondition.STORM, "GÖK GÜRÜLTÜLÜ FIRTINA", false, "ÖNİZLEME", defaultOfflineForecast()),
        WeatherState("BOLU · DÖRTDİVAN", -2, -6, 79, 16, WeatherCondition.SNOW, "KAR YAĞIŞLI", false, "ÖNİZLEME", defaultOfflineForecast()),
        WeatherState("BOLU · DÖRTDİVAN", 6, 4, 70, 7, WeatherCondition.NIGHT, "AÇIK GECE", false, "ÖNİZLEME", defaultOfflineForecast())
    )

    /**
     * Fetches live current weather + 3-day daily forecast from Open-Meteo (zero API key, zero ads).
     */
    fun fetchWeather(cityName: String, lat: Double, lon: Double, badge: String = "CANLI"): WeatherState? {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&forecast_days=3&timezone=auto",
            lat,
            lon
        )
        val body = httpGet(url) ?: return null
        return runCatching {
            val root = JSONObject(body)
            val cur = root.getJSONObject("current")
            val temp = Math.round(cur.getDouble("temperature_2m")).toInt()
            val feels = Math.round(cur.getDouble("apparent_temperature")).toInt()
            val humidity = Math.round(cur.getDouble("relative_humidity_2m")).toInt()
            val wind = Math.round(cur.getDouble("wind_speed_10m")).toInt()
            val code = cur.getInt("weather_code")
            val isDay = cur.optInt("is_day", 1) == 1
            val (cond, desc) = mapWmo(code, isDay)

            val dailyList = parseDailyForecast(root.optJSONObject("daily"))

            WeatherState(
                cityName = cityName.uppercase(trLocale),
                temperatureC = temp,
                feelsLikeC = feels,
                humidityPct = humidity,
                windKmh = wind,
                condition = cond,
                descriptionTr = desc,
                isLive = true,
                sourceBadge = badge,
                forecast = dailyList.ifEmpty { defaultOfflineForecast() }
            )
        }.getOrNull()
    }

    private fun parseDailyForecast(daily: JSONObject?): List<DailyForecast> {
        if (daily == null) return emptyList()
        val times = daily.optJSONArray("time") ?: return emptyList()
        val codes = daily.optJSONArray("weather_code") ?: return emptyList()
        val maxes = daily.optJSONArray("temperature_2m_max") ?: return emptyList()
        val mins = daily.optJSONArray("temperature_2m_min") ?: return emptyList()
        val precips = daily.optJSONArray("precipitation_probability_max")

        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = mutableListOf<DailyForecast>()
        val count = minOf(3, times.length(), codes.length(), maxes.length(), mins.length())

        for (i in 0 until count) {
            val dateStr = times.optString(i, "")
            val parsedDate = runCatching { parser.parse(dateStr) }.getOrNull()
            val cal = Calendar.getInstance()
            if (parsedDate != null) cal.time = parsedDate

            val dayName = when (i) {
                0 -> "BUGÜN"
                1 -> "YARIN"
                else -> trDays.getOrElse(cal.get(Calendar.DAY_OF_WEEK)) { "3. GÜN" }
            }
            val dateShort = if (parsedDate != null) {
                "${cal.get(Calendar.DAY_OF_MONTH)} ${trMonthsShort.getOrElse(cal.get(Calendar.MONTH)) { "" }}"
            } else ""

            val (cond, desc) = mapWmo(codes.optInt(i, 1), isDay = true)
            val maxC = Math.round(maxes.optDouble(i, 0.0)).toInt()
            val minC = Math.round(mins.optDouble(i, 0.0)).toInt()
            val precip = precips?.optInt(i, 0) ?: 0

            out.add(
                DailyForecast(
                    dayLabelTr = dayName,
                    dateShortTr = dateShort,
                    maxC = maxC,
                    minC = minC,
                    precipProbPct = precip,
                    condition = cond,
                    descriptionTr = desc
                )
            )
        }
        return out
    }

    /**
     * Detects approximate city over Wi-Fi using IP geolocation (useful on GPS-less Mi Stick 4K).
     */
    fun detectLocationViaWifiIp(): CityOption? {
        httpGet("https://ipwho.is/")?.let { body ->
            val parsed = runCatching {
                val obj = JSONObject(body)
                if (obj.optBoolean("success", false)) {
                    val city = obj.optString("city", "").trim()
                    val region = obj.optString("region", "").trim()
                    val lat = obj.getDouble("latitude")
                    val lon = obj.getDouble("longitude")
                    val displayName = when {
                        city.isNotEmpty() && region.isNotEmpty() && !city.equals(region, true) ->
                            "${region.uppercase(trLocale)} · ${city.uppercase(trLocale)}"
                        city.isNotEmpty() -> city.uppercase(trLocale)
                        region.isNotEmpty() -> region.uppercase(trLocale)
                        else -> "WI-FI KONUM"
                    }
                    CityOption(displayName, lat, lon, "Wi-Fi IP Konumu")
                } else null
            }.getOrNull()
            if (parsed != null) return parsed
        }

        httpGet("https://get.geojs.io/v1/ip/geo.json")?.let { body ->
            return runCatching {
                val obj = JSONObject(body)
                val city = obj.optString("city", "").trim()
                val region = obj.optString("region", "").trim()
                val lat = obj.getString("latitude").toDouble()
                val lon = obj.getString("longitude").toDouble()
                val label = (city.ifEmpty { region }.ifEmpty { "WI-FI KONUM" }).uppercase(trLocale)
                CityOption(label, lat, lon, "Wi-Fi IP Konumu")
            }.getOrNull()
        }

        return null
    }

    /**
     * Searches any city or district (e.g. "Dörtdivan", "Bolu", "Kadıköy") using Open-Meteo Geocoding.
     */
    fun searchCities(query: String): List<CityOption> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=tr&format=json"
        val body = httpGet(url) ?: return emptyList()

        return runCatching {
            val root = JSONObject(body)
            val arr = root.optJSONArray("results") ?: return emptyList()
            val list = mutableListOf<CityOption>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val name = item.optString("name", "").trim()
                val admin1 = item.optString("admin1", "").trim()
                val country = item.optString("country", "").trim()
                val lat = item.getDouble("latitude")
                val lon = item.getDouble("longitude")
                val display = if (admin1.isNotEmpty() && !admin1.equals(name, true)) {
                    "${admin1.uppercase(trLocale)} · ${name.uppercase(trLocale)}"
                } else {
                    name.uppercase(trLocale)
                }
                val detail = listOf(admin1, country).filter { it.isNotEmpty() }.joinToString(", ")
                list.add(CityOption(display, lat, lon, detail))
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun mapWmo(code: Int, isDay: Boolean): Pair<WeatherCondition, String> {
        return when (code) {
            0 -> if (isDay) WeatherCondition.CLEAR to "AÇIK VE GÜNEŞLİ" else WeatherCondition.NIGHT to "AÇIK GECE"
            1, 2 -> WeatherCondition.PARTLY_CLOUDY to "PARÇALI BULUTLU"
            3 -> WeatherCondition.CLOUDY to "ÇOK BULUTLU"
            45, 48 -> WeatherCondition.CLOUDY to "SİSLİ / PUSLU"
            51, 53, 55, 56, 57 -> WeatherCondition.RAIN to "ÇİSELEYEN YAĞMUR"
            61, 63, 65, 66, 67, 80, 81, 82 -> WeatherCondition.RAIN to "YAĞIŞLI"
            71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW to "KAR YAĞIŞLI"
            95, 96, 99 -> WeatherCondition.STORM to "FIRTINALI"
            else -> WeatherCondition.PARTLY_CLOUDY to "PARÇALI BULUTLU"
        }
    }

    private fun httpGet(urlString: String): String? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", "GlyphTVLauncher/1.0")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
