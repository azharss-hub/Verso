package com.example.music

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONObject

// Listening time and play counts, saved on the phone.
class ListenStats(context: Context) {
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
    private var dirty = 0

    // Song id -> milliseconds listened
    var songMs by mutableStateOf(read("songMs"))
        private set

    // Song id -> number of plays
    var songPlays by mutableStateOf(read("songPlays"))
        private set

    // Date (yyyy-MM-dd) -> milliseconds listened
    var dayMs by mutableStateOf(read("dayMs"))
        private set

    // "tanggal|idLagu" -> milidetik dan jumlah putar, "tanggal|jam" -> milidetik
    private var daySongMs by mutableStateOf(read("daySongMs"))
    private var dayPlays by mutableStateOf(read("dayPlays"))
    private var hourMs by mutableStateOf(read("hourMs"))
    // idLagu -> hari pertama didengar (epoch day)
    private var firstDay by mutableStateOf(read("firstDay"))

    fun songMsIn(days: Set<String>): Map<String, Long> = daySongMs.entries
        .filter { it.key.substringBefore('|') in days }
        .groupBy({ it.key.substringAfter('|') }, { it.value })
        .mapValues { it.value.sum() }

    fun playsIn(days: Set<String>): Long =
        dayPlays.filterKeys { it.substringBefore('|') in days }.values.sum()

    fun hoursIn(days: Set<String>?): Map<String, Long> =
        if (days == null) hourMs else hourMs.filterKeys { it.substringBefore('|') in days }

    fun newSongsIn(days: Set<String>): Int =
        firstDay.values.count { LocalDate.ofEpochDay(it).toString() in days }

    private fun markFirst(key: String) {
        if (key !in songMs && key !in songPlays) {
            firstDay = firstDay + (key to LocalDate.now().toEpochDay())
        }
    }

    private fun add(map: Map<String, Long>, key: String, value: Long) =
        map + (key to (map[key] ?: 0L) + value)

    val totalMs: Long get() = songMs.values.sum()
    val totalPlays: Long get() = songPlays.values.sum()

    private fun read(name: String): Map<String, Long> {
        val json = JSONObject(prefs.getString(name, "{}") ?: "{}")
        return json.keys().asSequence().associateWith { json.getLong(it) }
    }

    fun tick(id: Long, delta: Long) {
        val key = id.toString()
        val today = LocalDate.now().toString()
        markFirst(key)
        daySongMs = add(daySongMs, "$today|$key", delta)
        hourMs = add(hourMs, "$today|${LocalTime.now().hour}", delta)
        songMs = songMs + (key to (songMs[key] ?: 0L) + delta)
        dayMs = dayMs + (today to (dayMs[today] ?: 0L) + delta)
        dirty++
        if (dirty >= 10) flush()
    }

    fun countPlay(id: Long) {
        val key = id.toString()
        markFirst(key)
        dayPlays = add(dayPlays, "${LocalDate.now()}|$key", 1L)
        songPlays = songPlays + (key to (songPlays[key] ?: 0L) + 1L)
        dirty++
        flush()
    }

    fun flush() {
        if (dirty == 0) return
        dirty = 0
        // Data harian cukup disimpan 35 hari.
        val limit = LocalDate.now().minusDays(35).toString()
        fun recent(map: Map<String, Long>) = map.filterKeys { it.substringBefore('|') >= limit }
        daySongMs = recent(daySongMs)
        dayPlays = recent(dayPlays)
        hourMs = recent(hourMs)
        prefs.edit()
            .putString("daySongMs", JSONObject(daySongMs).toString())
            .putString("dayPlays", JSONObject(dayPlays).toString())
            .putString("hourMs", JSONObject(hourMs).toString())
            .putString("firstDay", JSONObject(firstDay).toString())
            .putString("songMs", JSONObject(songMs).toString())
            .putString("songPlays", JSONObject(songPlays).toString())
            .putString("dayMs", JSONObject(dayMs).toString())
            .apply()
    }

    fun reset() {
        songMs = emptyMap()
        songPlays = emptyMap()
        dayMs = emptyMap()
        daySongMs = emptyMap()
        dayPlays = emptyMap()
        hourMs = emptyMap()
        firstDay = emptyMap()
        dirty = 1
        flush()
    }
}
