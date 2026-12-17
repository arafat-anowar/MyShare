package com.photosync.android.data

import java.util.concurrent.TimeUnit

/**
 * Pure 30-day retention policy for soft-deleted local Trash items.
 * Never affects backups already uploaded to the user's PC.
 */
object TrashRetentionPolicy {
    const val RETENTION_DAYS = 30L
    val RETENTION_MILLIS: Long = TimeUnit.DAYS.toMillis(RETENTION_DAYS)

    fun cutoffMillis(nowMillis: Long = System.currentTimeMillis()): Long =
        nowMillis - RETENTION_MILLIS

    fun isExpired(trashedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean =
        nowMillis - trashedAtMillis >= RETENTION_MILLIS

    fun daysRemaining(trashedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val elapsedMillis = (nowMillis - trashedAtMillis).coerceAtLeast(0L)
        val remainingMillis = (RETENTION_MILLIS - elapsedMillis).coerceAtLeast(0L)
        val fullDays = TimeUnit.MILLISECONDS.toDays(remainingMillis).toInt()
        return if (remainingMillis > 0L && fullDays == 0) 1 else fullDays
    }
}
