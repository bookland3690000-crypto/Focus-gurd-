package com.example.domain

import com.example.data.local.FocusSessionEntity
import com.example.data.model.DailyFocusPoint
import com.example.data.model.FocusStatistics
import com.example.data.model.SessionType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object StatisticsCalculator {

    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dayLabelFormatter = SimpleDateFormat("EEE", Locale.US)
    private val fullDayFormatter = SimpleDateFormat("EEE, MMM d", Locale.US)

    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
        return dateFormatter.format(Date(nowMs))
    }

    fun calculate(
        sessions: List<FocusSessionEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): FocusStatistics {
        val focusSessions = sessions.filter { it.sessionType == SessionType.FOCUS.name }
        val todayKey = todayDateKey(nowMs)

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val last7Keys = mutableListOf<Pair<String, String>>()
        val tempCal = cal.clone() as Calendar
        tempCal.add(Calendar.DAY_OF_YEAR, -6)
        repeat(7) {
            val d = tempCal.time
            last7Keys += dateFormatter.format(d) to dayLabelFormatter.format(d)
            tempCal.add(Calendar.DAY_OF_YEAR, 1)
        }
        val weekKeySet = last7Keys.map { it.first }.toSet()

        val monthCal = cal.clone() as Calendar
        monthCal.add(Calendar.DAY_OF_YEAR, -29)
        val monthStartMs = monthCal.timeInMillis

        var todaySeconds = 0
        var todayCompleted = 0
        var weeklySeconds = 0
        var monthlySeconds = 0
        var totalCompleted = 0
        var longestSeconds = 0

        val secondsByDate = mutableMapOf<String, Int>()
        val completedByDate = mutableMapOf<String, Int>()

        for (session in focusSessions) {
            val sec = session.actualSeconds.coerceAtLeast(0)
            secondsByDate[session.dateKey] = (secondsByDate[session.dateKey] ?: 0) + sec
            if (session.completed) {
                totalCompleted++
                completedByDate[session.dateKey] = (completedByDate[session.dateKey] ?: 0) + 1
            }
            if (sec > longestSeconds) {
                longestSeconds = sec
            }
            if (session.dateKey == todayKey) {
                todaySeconds += sec
                if (session.completed) todayCompleted++
            }
            if (session.dateKey in weekKeySet) {
                weeklySeconds += sec
            }
            if (session.endedAtEpochMs >= monthStartMs) {
                monthlySeconds += sec
            }
        }

        val weeklyPoints = last7Keys.map { (key, label) ->
            DailyFocusPoint(
                dateKey = key,
                dayLabel = label,
                focusMinutes = ((secondsByDate[key] ?: 0) / 60),
                completedSessions = completedByDate[key] ?: 0
            )
        }

        val dailyStreak = computeStreak(completedByDate, nowMs)

        val bestDay = secondsByDate.maxByOrNull { it.value }
        val bestDayLabel = bestDay?.let { (key, _) ->
            runCatching {
                val parsed = dateFormatter.parse(key)
                if (parsed != null) fullDayFormatter.format(parsed) else key
            }.getOrDefault(key)
        } ?: "No sessions yet"
        val bestDayMinutes = (bestDay?.value ?: 0) / 60

        return FocusStatistics(
            todayFocusSeconds = todaySeconds,
            todayCompletedSessions = todayCompleted,
            weeklyFocusSeconds = weeklySeconds,
            monthlyFocusSeconds = monthlySeconds,
            totalCompletedSessions = totalCompleted,
            longestSessionSeconds = longestSeconds,
            dailyStreak = dailyStreak,
            mostProductiveDayLabel = bestDayLabel,
            mostProductiveDayMinutes = bestDayMinutes,
            weeklyPoints = weeklyPoints
        )
    }

    private fun computeStreak(completedByDate: Map<String, Int>, nowMs: Long): Int {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayKey = dateFormatter.format(cal.time)
        var streak = 0

        if ((completedByDate[todayKey] ?: 0) == 0) {
            // If user hasn't finished today's first session yet, check yesterday to preserve active streak
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        while (true) {
            val key = dateFormatter.format(cal.time)
            if ((completedByDate[key] ?: 0) > 0) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }
        return streak
    }

    fun formatDurationReadable(totalSeconds: Int): String {
        val safeSec = totalSeconds.coerceAtLeast(0)
        val hours = safeSec / 3600
        val minutes = (safeSec % 3600) / 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m"
            else -> "${safeSec}s"
        }
    }

    fun formatTimerClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
