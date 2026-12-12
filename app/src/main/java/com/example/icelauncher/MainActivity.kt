package com.example.icelauncher

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private var apps: List<ResolveInfo> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private var lastLocation: Location? = null
    private var needMediaAccess = false

    private lateinit var tvTemp: TextView
    private lateinit var tvWeather: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var npTitle: TextView
    private lateinit var npArtist: TextView
    private lateinit var btnPlay: ImageButton

    // Что показывать на боковых панелях (названия как в списке приложений).
    private val leftNames = listOf("Радио", "Музыка", "Видеоплеер", "Галерея", "Файлы")
    private val rightNames = listOf(
        "Bluetooth", "AUX", "Информация об автомобиле", "Аудио настройки", "Настройки"
    )

    private val navPackages = listOf(
        "ru.yandex.yandexnavi",
        "ru.yandex.yandexmaps",
        "ru.dublgis.dgismobile",
        "com.google.android.apps.maps",
        "com.waze"
    )

    private val locListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            lastLocation = location
            val kmh = if (location.hasSpeed()) (location.speed * 3.6f).toInt() else 0
            tvSpeed.text = "$kmh км/ч"
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

        override fun onProviderEnabled(provider: String) {}

        override fun onProviderDisabled(provider: String) {}
    }

    private val nowPlayingTask = object : Runnable {
        override fun run() {
            updateNowPlaying()
            handler.postDelayed(this, 2000L)
        }
    }

    private val weatherTask = object : Runnable {
        override fun run() {
            loadWeather()
            handler.postDelayed(this, if (lastLocation == null) 15000L else 1800000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvTemp = findViewById(R.id.tvTemp)
        tvWeather = findViewById(R.id.tvWeather)
        tvSpeed = findViewById(R.id.tvSpeed)
        npTitle = findViewById(R.id.npTitle)
        npArtist = findViewById(R.id.npArtist)
        btnPlay = findViewById(R.id.btnPlay)

        findViewById<View>(R.id.btnAll).setOnClickListener {
            startActivity(Intent(this, AppsActivity::class.java))
        }
        bindTile(R.id.tileRadio, "Радио")
        bindTile(R.id.tileMusic, "Музыка")
        bindTile(R.id.tileBt, "Bluetooth")
        bindTile(R.id.tileCar, "Информация об автомобиле")
        findViewById<View>(R.id.tileNav).setOnClickListener { launchNavigator() }

        findViewById<View>(R.id.btnPrev).setOnClickListener { sendKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        btnPlay.setOnClickListener { sendKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        findViewById<View>(R.id.btnNext).setOnClickListener { sendKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        npTitle.setOnClickListener { if (needMediaAccess) openNotificationAccess() }

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        startLocation()
    }

    override fun onResume() {
        super.onResume()
        apps = AppUtil.load(this)
        fillBar(R.id.barLeft, leftNames, 1)
        fillBar(R.id.barRight, rightNames, 0)
        startLocation()
        handler.post(nowPlayingTask)
        handler.post(weatherTask)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(nowPlayingTask)
        handler.removeCallbacks(weatherTask)
        try {
            (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(locListener)
        } catch (e: Exception) {
        }
    }

    private fun toast(text: String) =
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun bindTile(viewId: Int, name: String) {
        findViewById<View>(viewId).setOnClickListener {
            val app = AppUtil.find(this, apps, name)
            if (app != null) AppUtil.open(this, app) else toast("Не найдено: $name")
        }
    }

    private fun launchNavigator() {
        val app = navPackages.firstNotNullOfOrNull { pkg ->
            apps.firstOrNull { it.activityInfo.packageName == pkg }
        }
        if (app != null) AppUtil.open(this, app) else toast("Навигатор не установлен")
    }

    private fun fillBar(barId: Int, names: List<String>, keep: Int) {
        val bar = findViewById<LinearLayout>(barId)
        bar.removeViews(keep, bar.childCount - keep)
        for (name in names) {
            val app = AppUtil.find(this, apps, name) ?: continue
            val icon = ImageView(this).apply {
                setImageDrawable(app.loadIcon(packageManager))
                layoutParams = LinearLayout.LayoutParams(
                    AppUtil.dp(this@MainActivity, 48), AppUtil.dp(this@MainActivity, 48)
                ).apply {
                    topMargin = AppUtil.dp(this@MainActivity, 8)
                    bottomMargin = AppUtil.dp(this@MainActivity, 8)
                }
                setOnClickListener { AppUtil.open(this@MainActivity, app) }
            }
            bar.addView(icon)
        }
    }

    // ---------- Скорость ----------

    private fun startLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val lm = getSystemService(LOCATION_SERVICE) as LocationManager
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locListener)
            }
            if (lastLocation == null) {
                lastLocation = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }
        } catch (e: Exception) {
        }
    }

    // ---------- Погода (Open-Meteo, без ключа) ----------

    private fun loadWeather() {
        val loc = lastLocation ?: return
        Thread {
            try {
                val url = URL(
                    "https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}" +
                        "&longitude=${loc.longitude}&current=temperature_2m,weather_code&timezone=auto"
                )
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val cur = JSONObject(body).getJSONObject("current")
                val t = Math.round(cur.getDouble("temperature_2m")).toInt()
                val code = cur.getInt("weather_code")
                runOnUiThread {
                    tvTemp.text = "$t°"
                    tvWeather.text = weatherText(code)
                }
            } catch (e: Exception) {
            }
        }.start()
    }

    private fun weatherText(code: Int): String = when (code) {
        0 -> "Ясно"
        1, 2 -> "Малооблачно"
        3 -> "Пасмурно"
        45, 48 -> "Туман"
        in 51..57 -> "Морось"
        in 61..67 -> "Дождь"
        in 71..77 -> "Снег"
        in 80..82 -> "Ливень"
        85, 86 -> "Снегопад"
        in 95..99 -> "Гроза"
        else -> ""
    }

    // ---------- Плеер ----------

    private fun updateNowPlaying() {
        try {
            val msm = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            val controllers = msm.getActiveSessions(ComponentName(this, MediaListener::class.java))
            needMediaAccess = false
            val c = controllers.firstOrNull()
            if (c == null) {
                npTitle.text = "Ничего не играет"
                npArtist.text = ""
                btnPlay.setImageResource(android.R.drawable.ic_media_play)
                return
            }
            val md = c.metadata
            npTitle.text = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Играет"
            npArtist.text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
            btnPlay.setImageResource(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
        } catch (e: SecurityException) {
            needMediaAccess = true
            npTitle.text = "Нажми, чтобы показать трек"
            npArtist.text = "нужен доступ к уведомлениям"
        } catch (e: Exception) {
        }
    }

    private fun sendKey(code: Int) {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun openNotificationAccess() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (e: Exception) {
            toast("Включи Ice Launcher в настройках доступа к уведомлениям")
        }
    }
}
