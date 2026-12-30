package miwu.support.manager

import miwu.miot.model.spec.SpecAtt
import miwu.support.manager.PropertyStore.ReadMode

/** 单个属性的本地值与云端读数。由同一属性的读写流程独占。 */
internal class PropertyReadback(private val property: SpecAtt.Property) {
    val isPower = property.format == "bool" && "read" in property.access && property.name == "on"

    private class Target(
        val value: Any,
        var uncertainty: Throwable?,
        previous: Target?,
        confirmed: Any?,
    ) {
        var mode = ReadMode.Confirming
        val merged = previous != null
        private val returnsToStart = value == confirmed
        private var lastSample: Any? = previous?.lastSample ?: confirmed
        private var remaining: Int = previous?.remaining ?: 0

        init {
            if (value != (previous?.value ?: confirmed)) remaining++
        }

        /** 只统计真正下发的切换。关、开、关的第一次关即使带新时间戳也只是中间值。 */
        fun matches(sample: Any, newer: Boolean, allowUntimedMerge: Boolean): Boolean {
            val changed = sample != lastSample
            if (changed) {
                lastSample = sample
                if (remaining > 0) remaining--
            }
            if (sample != value) return false
            if (!merged || remaining == 0) return true
            // 时间戳没变的初始值仍是旧缓存。只有无时间戳的设备才需要按稳定值判断合并。
            return !changed && (newer || returnsToStart && allowUntimedMerge)
        }
    }

    var confirmed: Any? = null
        private set
    private var timestamp: Long? = null
    private var published: Any? = null
    private var target: Target? = null
    private var guardedPower = false
    private var powerToCheck: Boolean? = null

    val expected get() = target?.value
    val needsProtection get() = guardedPower || isPower && target != null
    val mode get() = target?.mode ?: if (powerToCheck != null) ReadMode.Confirming else ReadMode.Normal
    val needsFastRead get() = powerToCheck != null || !isPower && target != null

    fun preview(value: Any): Any? {
        powerToCheck = null
        return if (confirmed == null) null else change(value)
    }

    fun expect(value: Any, uncertainty: Throwable?) {
        target = Target(
            value = value,
            uncertainty = uncertainty,
            previous = target.takeIf { isPower },
            confirmed = confirmed,
        )
    }

    fun rollback(): Any? {
        // 后一条命令被拒绝，上一条已受理但还未确认的目标仍然有效。
        target?.uncertainty = null
        return (expected ?: confirmed)?.let(::change)
    }

    fun advance(mode: ReadMode): Boolean {
        if (target == null && !guardedPower) return false
        if (mode == ReadMode.Expired) guardedPower = false
        target?.mode = mode
        return true
    }

    fun canProbe(value: Any) = isPower && expected == null && confirmed != null && confirmed != value

    /** 反向操作可用匹配值解除排队，单独的慢写入只有更新时间前进才算有执行证据。 */
    fun matchesPower(value: Any, raw: Any?, updateTime: Long?, reversing: Boolean): Boolean {
        if (raw == null || property.normalizeValue(raw) != value) return false
        val time = updateTime?.takeIf { it > 0 }
        val previous = timestamp
        if (reversing) return previous == null || time != null && time >= previous
        return previous != null && time != null && time > previous
    }

    fun confirmPower(value: Any, updateTime: Long?) {
        confirmed = value
        timestamp = updateTime?.takeIf { it > 0 } ?: timestamp
        guardedPower = true
    }

    fun accept(raw: Any?, updateTime: Long?, mode: ReadMode): Reading {
        val time = updateTime?.takeIf { it > 0 }
        val previous = timestamp
        val stale = time != null && previous != null && time < previous
        val value = raw?.takeUnless { stale }?.let(property::normalizeValue)
            ?.takeIf { property.format != "bool" || it is Boolean }
        val current = target

        if (value == null) {
            powerToCheck = null
            if (mode != ReadMode.Expired) return Reading.Pending
            target = null
            return Reading(uncertainty = current?.uncertainty)
        }

        val newer = time != null && previous != null && time > previous
        if (time != null) timestamp = time
        if (current != null) {
            // 只按发起读取时的保护状态判断。保护期内再多次相同的旧值也不能覆盖本地目标。
            val allowUntimedMerge = mode == ReadMode.Protected && timestamp == null
            if (mode != ReadMode.Expired && !current.matches(value, newer, allowUntimedMerge)) {
                return Reading.Pending
            }
        } else if (isPower && !newer && needsRecheck(value)) {
            return Reading.Pending
        }

        // 连点后只读到了原始缓存，额外核实一次。后续相同读数不能提前撤销保护。
        val recheck = current?.merged == true && !newer && mode == ReadMode.Protected
        powerToCheck = if (recheck) value as? Boolean else null
        if (current != null || value != confirmed) {
            guardedPower = isPower && mode != ReadMode.Expired && current?.value == value
        }
        target = null
        confirmed = value
        val uncertainty = current?.takeIf { it.value != value }?.uncertainty
        return Reading(value, change(value) != null, uncertainty)
    }

    /** 保护期内的开关，或时间戳相同的读数，需要再读一次才能反向切换。 */
    private fun needsRecheck(value: Any): Boolean {
        if (!guardedPower && timestamp == null) return false
        if (value !is Boolean || value == confirmed || value == powerToCheck) return false
        powerToCheck = value
        return true
    }

    private fun change(value: Any): Any? {
        if (published == value) return null
        published = value
        return value
    }
}

internal data class Reading(
    val value: Any? = null,
    val changed: Boolean = false,
    val uncertainty: Throwable? = null,
) {
    companion object {
        val Pending = Reading()
    }
}
