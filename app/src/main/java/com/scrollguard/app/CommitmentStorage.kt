
package com.scrollguard.app

import android.content.Context
import java.util.Calendar

data class UserCommitment(
    val dailyLimit: Int,
    val startHour: Int,
    val endHour: Int,
    val committedAt: Long,
    val expiresAt: Long
)

object CommitmentStorage {

    private const val PREFS_NAME = "scrollguard_commitments"

    private const val KEY_LIMIT = "daily_limit"
    private const val KEY_START = "start_hour"
    private const val KEY_END = "end_hour"
    private const val KEY_COMMITTED_AT = "committed_at"
    private const val KEY_EXPIRES_AT = "expires_at"

    fun save(
        context: Context,
        dailyLimit: Int,
        startHour: Int,
        endHour: Int
    ): UserCommitment {

        require(dailyLimit in 5..500) { "Daily limit must be between 5 and 500." }
        require(startHour in 0..22) { "Start hour must be between 0 and 22." }
        require(endHour in (startHour + 1)..24) {
            "End hour must be after the start hour and no later than 24:00 (midnight)."
        }

        // Enforce the commitment lock in storage too, so callers outside the UI
        // cannot replace settings before the existing commitment expires.
        getActive(context)?.let { return it }

        val now = System.currentTimeMillis()

        val expiryCalendar = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 30)
        }

        val expiresAt = expiryCalendar.timeInMillis

        val prefs = context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        prefs.edit()
            .putInt(KEY_LIMIT, dailyLimit)
            .putInt(KEY_START, startHour)
            .putInt(KEY_END, endHour)
            .putLong(KEY_COMMITTED_AT, now)
            .putLong(KEY_EXPIRES_AT, expiresAt)
            .apply()

        return UserCommitment(
            dailyLimit = dailyLimit,
            startHour = startHour,
            endHour = endHour,
            committedAt = now,
            expiresAt = expiresAt
        )
    }

    fun getActive(context: Context): UserCommitment? {

        val prefs = context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)

        if (expiresAt == 0L || System.currentTimeMillis() >= expiresAt) {
            return null
        }

        return UserCommitment(
            dailyLimit = prefs.getInt(KEY_LIMIT, 20),
            startHour = prefs.getInt(KEY_START, 11),
            endHour = prefs.getInt(KEY_END, 23),
            committedAt = prefs.getLong(KEY_COMMITTED_AT, 0L),
            expiresAt = expiresAt
        )
    }
}
