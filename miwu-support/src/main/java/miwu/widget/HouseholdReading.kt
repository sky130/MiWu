package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

@Widget
@Header
@Bind<Property>("custom", "battery")
@Bind<Property>("custom", "volume-control")
@Bind<Property>("mattress", "on")
@Bind<Property>("mattress", "status")
@Bind<Property>("sperker", "play-pause")
@Bind<Property>("child-lock", "child-lock")
@Bind<Property>("electric-cup", "pattern")
@Bind<Property>("electric-cup", "current-temperature")
@Bind<Property>("myk-mry", "on")
@Bind<Property>("insecticide", "insecticide-left-level")
@Bind<Property>("function", "distance")
@Bind<Property>("robot", "fault")
@Bind<Property>("remote-control", "state")
@Bind<Property>("remote-control", "engrave-ratio")
@Bind<Property>("ambient-light", "on")
class HouseholdReading : MiwuWidget<String>() {
    override val allowWrite get() = false
    override val isMultiAttribute = true

    internal override fun accepts(property: SpecProperty): Boolean =
        profiles.any { profile -> profile.readings.any { it.accepts(property) } }

    private val reading by lazy {
        profiles.firstNotNullOfOrNull { profile ->
            if (miotSpecAtt.type !in profile.devices) return@firstNotNullOfOrNull null
            val service = miotSpecAtt.services.singleOrNull {
                it.type == profile.serviceUrn && (profile.siid == null || it.iid == profile.siid)
            } ?: return@firstNotNullOfOrNull null
            if (service.iid != siid) return@firstNotNullOfOrNull null
            profile.readings.firstOrNull { candidate ->
                service.properties.orEmpty().singleOrNull(candidate::accepts)?.iid == piid
            }
        }
    }

    internal override val isAvailable get() = reading != null
    val label get() = reading?.label.orEmpty()
    override val valueUnit get() = reading?.displayUnit ?: super.valueUnit

    override fun onBoundValue(value: Any) {
        val property = checkNotNull(field.boundProperty)
        val text = when (reading?.kind) {
            Kind.Switch -> (property.normalizeValue(value) as? Boolean)?.let {
                if (it) "已开启" else "已关闭"
            }
            Kind.State -> value.asIntOrNull()?.let { number ->
                valueList.singleOrNull { it.value == number }?.let {
                    it.descriptionTranslation.ifBlank { it.description }
                }
            }
            Kind.Number -> value.asIntOrNull()?.takeIf { number ->
                property.parsedValueRange?.let { number.toDouble() in it.min.toDouble()..it.max.toDouble() } == true
            }?.toString()
            null -> null
        }
        publishValue(text?.takeIf(String::isNotBlank) ?: "--")
    }

    private fun Any.asIntOrNull(): Int? {
        val number = this as? Number ?: return null
        return number.toInt().takeIf { it.toDouble() == number.toDouble() }
    }

    private enum class Kind { State, Switch, Number }

    private data class Reading(
        val propertyUrn: String,
        val label: String,
        val kind: Kind = Kind.State,
        val piid: Int? = null,
        val specUnit: String? = null,
        val displayUnit: String? = null,
        val uint8Max: Int? = null,
    ) {
        fun accepts(property: SpecProperty): Boolean {
            if (property.type != propertyUrn || (piid != null && property.iid != piid) || "read" !in property.access) {
                return false
            }
            if (uint8Max != null) {
                val range = property.parsedValueRange ?: return false
                if (property.format != "uint8" || range.min.toDouble() != 0.0 ||
                    range.max.toDouble() != uint8Max.toDouble() || range.step.toDouble() != 1.0
                ) return false
            }
            return when (kind) {
                Kind.State -> property.isInteger() && !property.valueList.isNullOrEmpty()
                Kind.Switch -> property.format == "bool" && property.valueList.isNullOrEmpty()
                Kind.Number -> property.hasIntRange() && property.isInteger() && property.valueList.isNullOrEmpty() &&
                    property.unit == specUnit
            }
        }
    }

    private data class Profile(
        val devices: Set<String>,
        val serviceUrn: String,
        val readings: List<Reading>,
        val siid: Int? = null,
    )

    private companion object {
        private const val BEDSTAND = "urn:miot-spec-v2:device:bedstand:0000A0D9:qushui-box:1"

        private val profiles = listOf(
            Profile(
                setOf("urn:miot-spec-v2:device:pet-toy:0000A0B5:miot-ff:1"),
                "urn:miot-spec-v2:service:ambient-light:0000789D:miot-ff:1",
                listOf(Reading("urn:miot-spec-v2:property:on:00000006:miot-ff:1", "氛围灯", Kind.Switch, piid = 1)),
                siid = 2,
            ),
            Profile(
                setOf("urn:miot-spec-v2:device:tracker:0000A039:913101-d1:1"),
                "urn:913101-spec:service:custom:00007801:913101-d1:1",
                listOf(
                    Reading(
                        "urn:913101-spec:property:battery:00000007:913101-d1:1",
                        "电量",
                        Kind.Number,
                        piid = 7,
                        uint8Max = 100,
                        specUnit = "percentage",
                        displayUnit = "%",
                    ),
                ),
                siid = 2,
            ),
            Profile(
                setOf("urn:miot-spec-v2:device:timer:0000A0BD:hoto-kt:1"),
                "urn:hoto-spec:service:custom:00007801:hoto-kt:1",
                listOf(
                    Reading(
                        "urn:hoto-spec:property:volume-control:00000001:hoto-kt:1",
                        "音量档位",
                        Kind.Number,
                        piid = 1,
                        uint8Max = 2,
                    ),
                ),
                siid = 6,
            ),
            mattressSwitch("fr1698-atm180:1"),
            mattressSwitch("fr1698-atbb50:1"),
            dualMattress("musi-mw1:1"),
            dualMattress("musi-mw2:1"),
            Profile(
                setOf(BEDSTAND), "urn:qushui-spec:service:sperker:00007801:qushui-box:1",
                listOf(Reading("urn:qushui-spec:property:play-pause:00000001:qushui-box:1", "播放状态")),
            ),
            Profile(
                setOf(BEDSTAND), "urn:qushui-spec:service:child-lock:00007802:qushui-box:1",
                listOf(Reading("urn:qushui-spec:property:child-lock:00000001:qushui-box:1", "童锁", Kind.Switch)),
            ),
            Profile(
                setOf("urn:miot-spec-v2:device:cup:0000A086:ym001-ymdrb:1"),
                "urn:ym001-spec:service:electric-cup:00007801:ym001-ymdrb:1",
                listOf(
                    Reading("urn:ym001-spec:property:pattern:00000003:ym001-ymdrb:1", "模式"),
                    Reading("urn:ym001-spec:property:current-temperature:00000004:ym001-ymdrb:1", "当前温度", Kind.Number),
                ),
            ),
            Profile(
                setOf("urn:miot-spec-v2:device:beauty-instrument:0000A0B0:qdmyk-mry01:1"),
                "urn:qdmyk-spec:service:myk-mry:00007801:qdmyk-mry01:1",
                listOf(Reading("urn:qdmyk-spec:property:on:00000001:qdmyk-mry01:1", "开关状态", Kind.Switch)),
            ),
            insecticide("miot-suh:1", "miot-suh:2"),
            insecticide("miot-1725:1"),
            Profile(
                setOf("urn:miot-spec-v2:device:rangefinder:0000A0BB:fnirsi-fn40m:1"),
                "urn:fnirsi-spec:service:function:00007801:fnirsi-fn40m:1",
                // 中文规格标为“距离（mm）”，测量单位设置是另一属性。
                listOf(Reading("urn:fnirsi-spec:property:distance:00000001:fnirsi-fn40m:1", "距离", Kind.Number, displayUnit = "mm")),
            ),
            Profile(
                setOf("urn:miot-spec-v2:device:robot:0000A05D:rhj-l81:1"),
                "urn:miot-spec-v2:service:robot:000078A7:rhj-l81:1",
                listOf(Reading("urn:miot-spec-v2:property:fault:00000009:rhj-l81:1", "故障")),
            ),
            Profile(
                setOf("urn:miot-spec-v2:device:engraving-machine:0000A0B1:fengmi-demo01:1"),
                "urn:fengmi-spec:service:remote-control:00007801:fengmi-demo01:1",
                listOf(
                    Reading("urn:fengmi-spec:property:state:00000001:fengmi-demo01:1", "工作状态"),
                    Reading("urn:fengmi-spec:property:engrave-ratio:00000018:fengmi-demo01:1", "雕刻进度", Kind.Number),
                ),
            ),
            Profile(
                setOf("urn:miot-spec-v2:device:roller-shutter:0000A0C2:shuse-sr01:1"),
                "urn:miot-spec-v2:service:ambient-light:0000789D:shuse-sr01:1",
                // 该型号复用 ambient-light，只有 2/1 在中文规格中标为电机状态。
                listOf(Reading("urn:miot-spec-v2:property:on:00000006:shuse-sr01:1", "电机状态", piid = 1)),
                siid = 2,
            ),
        )

        private fun mattressSwitch(suffix: String) = Profile(
            setOf("urn:miot-spec-v2:device:mattress:0000A088:$suffix"),
            "urn:miot-spec-v2:service:mattress:000078DB:$suffix",
            listOf(Reading("urn:miot-spec-v2:property:on:00000006:$suffix", "开关状态", Kind.Switch)),
        )

        private fun dualMattress(suffix: String): Profile {
            val status = "urn:miot-spec-v2:property:status:00000007:$suffix"
            return Profile(
                setOf("urn:miot-spec-v2:device:mattress:0000A088:$suffix"),
                "urn:miot-spec-v2:service:mattress:000078DB:$suffix",
                listOf(Reading(status, "左侧工作状态", piid = 3), Reading(status, "右侧工作状态", piid = 4)),
            )
        }

        private fun insecticide(suffix: String, vararg otherVersions: String) = Profile(
            (listOf(suffix) + otherVersions).mapTo(mutableSetOf()) { "urn:miot-spec-v2:device:insect-killer:0000A0E3:$it" },
            "urn:miot-spec-v2:service:insecticide:00007934:$suffix",
            listOf(Reading("urn:miot-spec-v2:property:insecticide-left-level:00000515:$suffix",
                "灭虫剂剩余量", Kind.Number, specUnit = "times", displayUnit = "次")),
        )
    }
}
