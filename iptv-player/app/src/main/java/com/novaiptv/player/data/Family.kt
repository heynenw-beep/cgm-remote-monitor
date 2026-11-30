package com.novaiptv.player.data

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Viewing time of one profile, kept on the device for 30 days: seconds per day and per title.
 * Used for the daily limit and the viewing report. Format: {"yyyy-MM-dd": {"<title>": seconds}}.
 */
class WatchLog(private val days: Map<String, Map<String, Int>> = emptyMap()) {

    fun add(title: String, seconds: Int, now: Long = System.currentTimeMillis()): WatchLog {
        val today = day(now)
        val m = days.toMutableMap()
        val d = m[today].orEmpty().toMutableMap()
        d[title] = (d[title] ?: 0) + seconds
        m[today] = d
        val oldest = day(now - 30L * 24 * 3600_000)
        return WatchLog(m.filterKeys { it >= oldest })
    }

    fun secondsOn(day: String): Int = days[day]?.values?.sum() ?: 0
    fun today(now: Long = System.currentTimeMillis()) = secondsOn(day(now))

    /** Last [count] days, oldest first: (day, seconds). */
    fun lastDays(count: Int, now: Long = System.currentTimeMillis()): List<Pair<String, Int>> =
        (count - 1 downTo 0).map { day(now - it * 24L * 3600_000) }.map { it to secondsOn(it) }

    /** Most watched titles over the last [daysBack] days. */
    fun top(count: Int, daysBack: Int = 7, now: Long = System.currentTimeMillis()): List<Pair<String, Int>> {
        val from = day(now - (daysBack - 1) * 24L * 3600_000)
        val total = HashMap<String, Int>()
        days.filterKeys { it >= from }.values.forEach { d -> d.forEach { (t, s) -> total[t] = (total[t] ?: 0) + s } }
        return total.entries.sortedByDescending { it.value }.take(count).map { it.key to it.value }
    }

    fun toJson(): String = JSONObject().apply { days.forEach { (d, m) -> put(d, JSONObject(m as Map<*, *>)) } }.toString()

    companion object {
        fun day(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

        fun fromJson(json: String?): WatchLog = runCatching {
            val o = JSONObject(json ?: "{}")
            WatchLog(o.keys().asSequence().associateWith { d ->
                val m = o.getJSONObject(d)
                m.keys().asSequence().associateWith { m.getInt(it) }
            })
        }.getOrDefault(WatchLog())
    }
}

/** Followed series of one profile: show name → number of episodes known when last seen. */
object FollowedShows {
    fun fromJson(json: String?): Map<String, Int> = runCatching {
        val o = JSONObject(json ?: "{}")
        o.keys().asSequence().associateWith { o.getInt(it) }
    }.getOrDefault(emptyMap())

    fun toJson(map: Map<String, Int>): String = JSONObject(map as Map<*, *>).toString()

    /** Shows that have more episodes now than when last seen: name → number of new episodes. */
    fun newEpisodes(followed: Map<String, Int>, current: Map<String, Int>): Map<String, Int> =
        followed.mapNotNull { (name, seen) -> current[name]?.let { now -> if (now > seen && seen >= 0) name to (now - seen) else null } }.toMap()
}
