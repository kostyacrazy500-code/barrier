package com.barrier.app.blocking

import com.barrier.app.data.BlockInfo
import com.barrier.app.data.BlockStore
import com.barrier.app.data.Schedule

object BlockEngine {

    fun manualRuleFor(pkg: String, now: Long): com.barrier.app.data.AppRule? =
        BlockStore.rules.value.firstOrNull { it.pkg == pkg && it.isActive(now) }

    fun scheduleFor(pkg: String, now: Long): Schedule? =
        BlockStore.schedules.value.firstOrNull {
            pkg in it.packages && it.isActiveAt(now) && !BlockStore.isSchedulePaused(it.id, now)
        }

    fun blockInfo(pkg: String, now: Long = System.currentTimeMillis()): BlockInfo? {
        if (!BlockStore.blockingEnabled.value) return null
        manualRuleFor(pkg, now)?.let {
            return BlockInfo(pkg = pkg, kind = BlockInfo.Kind.MANUAL, until = it.until)
        }
        scheduleFor(pkg, now)?.let {
            return BlockInfo(
                pkg = pkg,
                kind = BlockInfo.Kind.SCHEDULE,
                until = it.windowEnd(now),
                scheduleId = it.id,
                scheduleName = it.name
            )
        }
        return null
    }

    fun isBlocked(pkg: String, now: Long = System.currentTimeMillis()): Boolean =
        blockInfo(pkg, now) != null
}
