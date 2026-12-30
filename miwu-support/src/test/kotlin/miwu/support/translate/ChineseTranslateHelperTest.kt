package miwu.support.translate

import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.spec.SpecAtt.Property.Value
import miwu.support.api.WidgetObserver
import miwu.widget.MediaPlayingState
import miwu.widget.ModeButton
import miwu.widget.PowerSwitchButton
import miwu.widget.SensorReading
import miwu.widget.loadDeviceWidgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChineseTranslateHelperTest {
    private val translator = ChineseTranslateHelper

    @Test
    fun translatesWholeLabelsWithoutChangingUnknownNamesOrReplacingSpecificChineseLabels() {
        assertEquals("移动状态", translator.translate("Motion State", "   "))
        assertEquals("光照强度", translator.translate("ILLUMINATION"))
        assertEquals("无移动时长", translator.translate("no_motion-duration"))
        assertEquals("风扇", translator.translate("fan"))
        assertEquals("送风", translator.translate("Fan"))
        assertEquals("电源", translator.translate("Power"))
        assertEquals("功率", translator.translate("Electric Power"))
        assertEquals("低", translator.translate("Low"))
        assertEquals("天然气浓度（%LEL）", translator.translate("Gas Concentration", "天燃气浓度%LEL"))
        assertEquals("存在状态", translator.translate("Occupancy Status", "有人无人状态"))
        assertEquals("天然气泄漏", translator.translate("Alarm", "天然气泄漏"))
        assertEquals("自定义夜灯", translator.translate("Light", "自定义夜灯"))
        for (name in listOf("USB", "PM2.5", "Xiaomi Fan 2", "output-12-A", "3 Minutes Left", "60%")) {
            assertEquals(name, translator.translate(name))
        }
    }

    @Test
    fun valueTranslationUsesPropertyContextAndSkipsInvalidStatusLabels() {
        assertEquals("开关", translator.translate("On"))
        assertEquals("已开启", translator.translateValue("status", "On", "On"))
        assertEquals("停止", translator.translateValue("playing-state", "Stop", "0"))
        assertEquals("充电中", translator.translateValue("charging-state", "Charging", "123"))
        assertEquals("送风", translator.translateValue("mode", "Fan", "风扇"))
        assertEquals("异常", translator.translateValue("status", "Error", "暂停"))
        assertEquals("3", translator.translateValue("fan-level", "High", "3"))
        assertEquals("未知", translator.translateValue("occupancy-status", "Has Someone", "勿用，作废参数"))
        assertEquals("已暂停", translator.translateValue("status", "Paused", "null"))
        assertEquals("开关 16", translator.translate("Sixteenth Switch Service"))
        assertEquals("光照强度", translator.translate("Illumination", "亮度"))
        assertEquals("亮度", translator.translate("Brightness", "亮度"))
    }

    @Test
    fun translatesAirflowModesAndAuxiliaryReadings() {
        assertEquals("雾量", translator.translateValue("mode", "Mist", ""))
        assertEquals("恒湿", translator.translateValue("mode", "Constant Humidity", ""))
        assertEquals("温度", translator.translate("Temperature", "温度值"))
        assertEquals("充电状态", translator.translate("Charging State", "电池充电状态"))
        assertEquals("风速", translator.translate("Fan Level", "风速对应挡位"))
        assertEquals("滤芯寿命", translator.translate("filter-life-level"))
        assertEquals("PPC滤芯", translator.translate("Filter", "PPC滤芯"))
    }

    @Test
    fun durationAndNumberedLabelsKeepTheOriginalNumber() {
        assertEquals("1 秒", translator.translate("1 Second"))
        assertEquals("2 分钟", translator.translate("2 Minutes"))
        assertEquals("0.5 小时", translator.translate("0.5 hours"))
        assertEquals("通道 12", translator.translate("Switch", "output-12"))
        assertEquals("3 档", translator.translate("Level3"))
        assertEquals("2 档", translator.translate("Level2", "2挡"))
    }

    @Test
    fun motionSensorWithMissingDescriptionsUsesSpecNamesAndTranslatedDuration() {
        val property = SpecAtt.Property(
            access = listOf("read"), description = "", format = "uint16", iid = 3,
            type = "urn:miot-spec-v2:property:no-motion-duration:000000CB", unit = "minutes",
            valueList = listOf(Value("2 Minutes", 2)),
        )
        val service = SpecAtt.Service(
            description = "", iid = 2, properties = listOf(property),
            type = "urn:miot-spec-v2:service:motion-sensor:00007825",
        )
        val spec = SpecAtt("test", listOf(service), "urn:miot-spec-v2:device:motion-sensor:0000A014:lumi-aq2:1")
        val sensor = loadDeviceWidgets(spec, translator).single() as SensorReading
        assertEquals("人体传感器", sensor.serviceDescriptionTranslation)
        assertEquals("无移动时长", sensor.descriptionTranslation)
        val values = mutableListOf<String>()
        sensor.addObserver(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { values.add(value) }
        })
        sensor.dispatchProperty(2, 3, 2)
        sensor.dispatchProperty(2, 3, 42)
        assertEquals(listOf("2 分钟", "--"), values)
    }

    @Test
    fun partiallyTranslatedSpeakerUsesLocalEnumLabelsWithoutChangingTheSpec() {
        val stop = Value("Stop", 3)
        val property = SpecAtt.Property(
            access = listOf("read"), description = "Playing State", format = "uint8", iid = 1,
            type = "urn:miot-spec-v2:property:playing-state:00000041",
            valueList = listOf(Value("Playing", 1), stop, Value("Pause", 2)),
        )
        val service = SpecAtt.Service(
            description = "Play Control", iid = 3, properties = listOf(property),
            type = "urn:miot-spec-v2:service:play-control:0000781D",
        )
        val spec = SpecAtt("test", listOf(service), "urn:miot-spec-v2:device:speaker:0000A015:xiaomi-qh2p:1")
        spec.initVariable()
        spec.convertLanguage(mapOf("service:003:property:001:valuelist:000" to "正在播放"))
        val speaker = loadDeviceWidgets(spec, translator).single() as MediaPlayingState
        assertEquals("播放状态", speaker.descriptionTranslation)
        assertEquals("正在播放", speaker.labelFor(1))
        assertEquals("暂停", speaker.labelFor(2))
        assertEquals("停止", speaker.labelFor(3))
        assertNull(speaker.labelFor(0))
        assertEquals("Stop", stop.descriptionTranslation)
        assertEquals("Stop", (loadDeviceWidgets(spec).single() as MediaPlayingState).labelFor(3))
    }

    @Test
    fun modeLabelsKeepRawCommandNamesAndNonSequentialIds() {
        val property = SpecAtt.Property(
            access = listOf("read", "write"), description = "Mode", format = "uint8", iid = 2,
            type = "urn:miot-spec-v2:property:mode:00000008",
            valueList = listOf(Value("Cool", 7), Value("Fan", 3)),
        )
        val service = SpecAtt.Service(
            description = "Air Conditioner", iid = 2, properties = listOf(property),
            type = "urn:miot-spec-v2:service:air-conditioner:0000780F",
        )
        val spec = SpecAtt("test", listOf(service), "urn:miot-spec-v2:device:air-conditioner:0000A004:lumi-mcn02:1")
        val modes = loadDeviceWidgets(spec, translator).filterIsInstance<ModeButton>()
        assertEquals(listOf("制冷", "送风"), modes.map { it.descriptionTranslation })
        assertEquals(listOf("Cool", "Fan"), modes.map { it.description })
        assertEquals(listOf(7, 3), modes.map { it.defaultValue })
    }

    @Test
    fun relayPreservesNumberedOutputsAndDisambiguatesRepeatedTranslatedNames() {
        val power = SpecAtt.Property(
            access = listOf("read", "write"), description = "Switch Status", format = "bool", iid = 1,
            type = "urn:miot-spec-v2:property:on:00000006",
        )
        val services = (2..5).map {
            SpecAtt.Service(
                description = "Switch", iid = it, properties = listOf(power),
                type = "urn:miot-spec-v2:service:switch:0000780C",
            )
        }
        val spec = SpecAtt("test", services, "urn:miot-spec-v2:device:relay:0000A03D:bymiot-wlv1:1")
        spec.convertLanguage(mapOf("service:002" to "output-1", "service:003" to "output-2", "service:004" to "开关"))
        val buttons = loadDeviceWidgets(spec, translator).filterIsInstance<PowerSwitchButton>()
        assertEquals(listOf("通道 1", "通道 2", "开关 3", "开关 4"), buttons.map { it.title })
    }
}
