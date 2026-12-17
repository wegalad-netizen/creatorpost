package com.creatorpost

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class TimingActivity : Activity() {

    companion object {
        private const val REQ_NOTIF = 20
        private val BUCKETS = arrayOf(
            "Night (23\u20135)",
            "Morning (6\u201310)",
            "Midday (11\u201314)",
            "Afternoon (15\u201318)",
            "Evening (19\u201322)"
        )
    }

    private lateinit var store: Store
    private lateinit var stats: TextView
    private lateinit var nowStatus: TextView
    private lateinit var growth: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_timing)
        store = Store(this)
        stats = findViewById(R.id.personal_stats)
        nowStatus = findViewById(R.id.now_status)
        growth = findViewById(R.id.growth_stats)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_remind).setOnClickListener { scheduleReminder() }
    }

    override fun onResume() {
        super.onResume()
        updateNowStatus()
        updateStats()
        updateGrowth()
    }

    // 0 = low attention, 1 = ok, 2 = strong
    private fun score(hour: Int, dow: Int): Int {
        val weekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
        if (weekend) {
            if ((hour in 9..11) || (hour in 19..22)) return 2
            if (hour in 12..18) return 1
            return 0
        }
        if ((hour in 14..17) || (hour in 18..21)) return 2
        if ((hour in 11..13) || (hour in 6..10)) return 1
        return 0
    }

    private fun nextGoodTime(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        for (i in 0 until 7 * 24) {
            c.add(Calendar.HOUR_OF_DAY, 1)
            if (score(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.DAY_OF_WEEK)) == 2) {
                return c.timeInMillis
            }
        }
        return System.currentTimeMillis() + 3600_000L
    }

    private fun formatTime(millis: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(millis))

    private fun updateNowStatus() {
        val c = Calendar.getInstance()
        val s = score(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.DAY_OF_WEEK))
        nowStatus.setText(
            when (s) {
                2 -> R.string.now_good
                1 -> R.string.now_ok
                else -> -1
            }
        )
        if (s == 0) nowStatus.text = getString(R.string.now_low, formatTime(nextGoodTime()))
    }

    private fun bucket(hour: Int): Int = when {
        hour >= 23 || hour < 6 -> 0
        hour < 11 -> 1
        hour < 15 -> 2
        hour < 19 -> 3
        else -> 4
    }

    private fun updateStats() {
        val history = store.getHistory()
        val total = LongArray(5)
        val count = IntArray(5)
        var withViews = 0
        for (e in history) {
            if (e.views <= 0 || e.time <= 0) continue
            withViews++
            val c = Calendar.getInstance()
            c.timeInMillis = e.time
            val b = bucket(c.get(Calendar.HOUR_OF_DAY))
            total[b] += e.views.toLong()
            count[b]++
        }
        if (withViews == 0) {
            stats.setText(R.string.stats_empty)
            return
        }
        val rows = (0 until 5).filter { count[it] > 0 }
            .map { Triple(total[it] / count[it], it, count[it]) }
            .sortedByDescending { it.first }
        val sb = StringBuilder(getString(R.string.stats_heading)).append('\n')
        for ((avg, b, n) in rows) {
            sb.append(
                String.format(
                    Locale.US, "\u2022 %s \u2014 avg %,d views (%d post%s)\n",
                    BUCKETS[b], avg, n, if (n == 1) "" else "s"
                )
            )
        }
        stats.text = sb.toString().trim()
    }

    private fun updateGrowth() {
        val history = store.getHistory()
        val days = HashSet<String>()
        val fmt = java.text.SimpleDateFormat("yyyyMMdd", Locale.US)
        val now = Calendar.getInstance()
        val week = now.get(Calendar.WEEK_OF_YEAR)
        val year = now.get(Calendar.YEAR)
        var thisWeek = 0
        for (e in history) {
            if (e.time <= 0) continue
            val c = Calendar.getInstance()
            c.timeInMillis = e.time
            days.add(fmt.format(c.time))
            if (c.get(Calendar.WEEK_OF_YEAR) == week && c.get(Calendar.YEAR) == year) thisWeek++
        }
        var streak = 0
        val walk = Calendar.getInstance()
        if (!days.contains(fmt.format(walk.time))) walk.add(Calendar.DAY_OF_YEAR, -1)
        while (days.contains(fmt.format(walk.time))) {
            streak++
            walk.add(Calendar.DAY_OF_YEAR, -1)
        }
        growth.text = getString(R.string.growth_stats, streak, thisWeek)
    }

    private fun scheduleReminder() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
        val whenMillis = nextGoodTime()
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            this, 0, Intent(this, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, pi)
        Toast.makeText(
            this, getString(R.string.reminder_set, formatTime(whenMillis)), Toast.LENGTH_LONG
        ).show()
    }
}
