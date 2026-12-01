
package com.scrollguard.app

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DailyCounterStorage {

    private const val PREFS_NAME = "scrollguard_daily_counter"
    private const val KEY_DATE = "counter_date"
    private const val KEY_COUNT = "daily_count"

    private fun today(): String {
        return SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.getDefault()
        ).format(Date())
    }

    fun getCount(context: Context): Int {
        val prefs = context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        val currentDate = today()
        val savedDate = prefs.getString(KEY_DATE, "")

        if (savedDate != currentDate) {
            prefs.edit()
                .putString(KEY_DATE, currentDate)
                .putInt(KEY_COUNT, 0)
                .apply()

            return 0
        }

        return prefs.getInt(KEY_COUNT, 0)
    }

    fun increment(context: Context): Int {
        val prefs = context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        val currentDate = today()
        val savedDate = prefs.getString(KEY_DATE, "")

        val currentCount = if (savedDate == currentDate) {
            prefs.getInt(KEY_COUNT, 0)
        } else {
            0
        }

        val newCount = currentCount + 1

        prefs.edit()
            .putString(KEY_DATE, currentDate)
            .putInt(KEY_COUNT, newCount)
            .apply()

        return newCount
    }
}
