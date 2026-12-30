package miwu.widget

import miwu.miot.model.spec.SpecAtt
import miwu.support.translate.ChineseTranslateHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimateDeviceTest {
    @Test
    fun fanChoosesOneWritableSpeedWithinEachServiceAndKeepsItsModeSeparate() {
        val gears = fan(2, 1, "Level1", "Level2", "Level3", "Level4")
        val mode = property(3, "mode:00000008", "uint8")
            .copy(valueList = values(0, "Straight Wind", "Natural Wind"))
        val swing = property(4, "horizontal-swing:00000017", "bool").copy(description = "Horizontal Swing")
        val speed = property(10, "speed-level:00000023", "uint8", listOf(1, 100, 1))
        val spec = SpecAtt(
            "Fan", listOf(
                service(2, "fan:00007808", power(), gears, mode, swing, speed),
                service(3, "fan:00007808", gears),
            ), "urn:miot-spec-v2:device:fan:0000A005:dmaker-p10:2",
        )
        val widgets = loadDeviceWidgets(spec, ChineseTranslateHelper)
        val sliders = widgets.filterIsInstance<FanLevelController>()
        assertEquals(listOf(2 to 10, 3 to 2), sliders.flatMap { it.propertyKeys() })
        assertEquals(60, sliders.first().manualLevel(59))
        assertEquals(listOf("直吹风", "自然风"), widgets.filterIsInstance<ModeButton>().map { it.descriptionTranslation })
        val toggle = widgets.filterIsInstance<SwitchButton>().single()
        assertEquals("左右摇头", toggle.title)
        assertEquals(4, toggle.piid)
    }

    @Test
    fun portableFanReadsChargingStateWithoutEnablingGattControls() {
        val device = "urn:miot-spec-v2:device:fan:0000A005:zw1688-y13:1"
        val state = property(1034, "charging-state:00000015:zw1688-y13:1", "uint8").copy(
            access = listOf("notify", "read"), source = 4, gattAccess = listOf("notify"),
            valueList = values(0, "Not Charging", "Charging", "Full"),
        )
        val battery = service(2, "battery:00007805:zw1688-y13:1", state)
        val fan = service(3, "fan:00007808", power().copy(access = emptyList(), gattAccess = listOf("read", "write")))
        val reading = load(device, battery, fan).single() as ApplianceReading
        assertEquals(setOf(2 to 1034), reading.propertyKeys())
        assertFalse(reading.allowWrite)
        val gatt = state.copy(access = listOf("notify"), gattAccess = listOf("read"))
        assertTrue(load(device, battery.copy(properties = listOf(gatt)), fan).isEmpty())
    }

    @Test
    fun fanFallsBackToGearsWhenFineSpeedIsAmbiguousOrUnusable() {
        val gears = fan(2, 1, "Level1", "Level2")
        val speed = property(10, "speed-level:00000023", "uint8", listOf(1, 100, 1))
        fun slider(vararg alternatives: SpecAtt.Property) = load(
            "urn:miot-spec-v2:device:fan:0000A005:dmaker-p10:2",
            service(2, "fan:00007808", gears, *alternatives),
        ).filterIsInstance<FanLevelController>().single()

        for (invalid in listOf(
            speed.copy(access = listOf("read")),
            speed.copy(access = listOf("write"), gattAccess = listOf("read")),
            speed.copy(type = "urn:vendor-spec:property:speed-level:00000023"),
            speed.copy(type = "urn:miot-spec-v2:property:speed-level:00000023FFFF"),
            speed.copy(valueRange = listOf(1, 100, 0)),
            speed.copy(valueRange = listOf(1, 100, 101)),
        )) assertEquals(2, slider(invalid).piid)
        assertEquals(2, slider(speed, speed.copy(iid = 11)).piid)
        val stepless = speed.copy(
            type = "urn:miot-spec-v2:property:fan-level:00000016:zhimi-v3:1",
            iid = 6, description = "Stepless Fan Level",
        )
        assertEquals(6, slider(stepless).piid)
        assertEquals(2, slider(stepless.copy(access = listOf("read"))).piid)
        assertEquals(2, slider(stepless, speed).piid)
    }

    @Test
    fun purifierShowsItsOwnSpeedsAndModeWithoutTheFavoriteServiceOrScreenSwitch() {
        val mode = property(5, "mode:00000008", "uint8")
            .copy(valueList = values(0, "Auto", "Sleep", "Favorite", "None"))
        val spec = SpecAtt(
            "Air Purifier", listOf(
                service(2, "air-purifier:00007811", power(2), fan(4, 1, "Level1", "Level2", "Level3"), mode),
                service(3, "environment:0000780A", property(6, "pm2.5-density:00000034", "float")),
                service(4, "screen:00007806", power()),
                service(9, "air-purifier-favorite:00007800", fan(1, 0, "Low", "High")),
            ), "urn:miot-spec-v2:device:air-purifier:0000A007:zhimi-ma4:2",
        )
        val widgets = loadDeviceWidgets(spec, ChineseTranslateHelper)
        assertEquals(2, widgets.filterIsInstance<SwitchButton>().single().siid)
        assertEquals(3, widgets.filterIsInstance<Text>().single().siid)
        val fan = widgets.filterIsInstance<FanLevelController>().single()
        assertEquals(2, fan.siid)
        assertEquals(null, fan.automatic)
        assertEquals(listOf("自动", "睡眠", "最爱", "手动"), widgets.filterIsInstance<ModeButton>().map {
            it.descriptionTranslation
        })
    }

    @Test
    fun numericControlsShortenOnlyRecognizedTargetLabels() {
        val humidity = property(5, "target-humidity:00000022", "uint8", listOf(40, 90, 5), "percentage")
        val spec = SpecAtt(
            "加湿器", listOf(service(
                2, "humidifier:00007818",
                humidity.copy(description = "Target Humidity"),
                humidity.copy(iid = 6, description = "设定湿度"),
                humidity.copy(iid = 7, description = "目标湿度上限"),
            )), "urn:miot-spec-v2:device:humidifier:0000A00E:zjcskj-v1:1",
        )
        val controls = loadDeviceWidgets(spec, ChineseTranslateHelper).filterIsInstance<NumberValueController>()
        assertEquals(listOf("湿度", "湿度", "目标湿度上限"), controls.map { it.controlLabel })
        assertEquals("目标湿度", controls.first().descriptionTranslation)
    }

    @Test
    fun humidifierUsesItsTargetHumidityStepAndDeclaredFanLevels() {
        val widgets = load(
            "urn:miot-spec-v2:device:humidifier:0000A00E:zjcskj-v1:1:0000D061",
            service(
                2, "humidifier:00007818", power(),
                fan(4, 1, "Level1", "Level2", "Level3"),
                property(5, "target-humidity:00000022", "uint8", listOf(40, 90, 5), "percentage"),
            ),
        )

        assertEquals(3, widgets.size)
        val power = widgets.filterIsInstance<SwitchBar>().single()
        assertFalse(power.canToggle)
        power.toggle()
        power.dispatchProperty(2, 1, false)
        assertTrue(power.canToggle)
        val humidity = widgets.filterIsInstance<NumberValueController>().single()
        assertFalse(humidity.canIncrease)
        humidity.increase()
        assertEquals(45, humidity.offset(40.0, 1))
        humidity.dispatchProperty(2, 5, 90)
        assertFalse(humidity.canIncrease)
        assertTrue(humidity.canDecrease)
        val fan = widgets.filterIsInstance<FanLevelController>().single()
        assertEquals(listOf(1, 2, 3), fan.valueList.map { it.value })
    }

    @Test
    fun heaterIgnoresScreenPowerAndMode() {
        val widgets = load(
            "urn:miot-spec-v2:device:heater:0000A01A:lsg-zpst26:1",
            service(
                2, "heater:0000782E", power(),
                property(3, "mode:00000008", "uint8").copy(valueList = values(0, "Manual", "Constant Temperature")),
                targetTemperature(5, 15, 40, 1),
            ),
            service(3, "screen:00007806", power()),
        )

        assertEquals(2, widgets.size)
        assertEquals(2, widgets.filterIsInstance<SwitchBar>().single().siid)
        assertEquals(15 to 40, widgets.filterIsInstance<NumberValueController>().single().valueRange)
    }

    @Test
    fun thermostatAdjustsOnlyTheSetPointInHalfDegrees() {
        val widgets = load(
            "urn:miot-spec-v2:device:thermostat:0000A031:linp-th113:1",
            service(
                2, "thermostat:0000784A", power(), targetTemperature(5, 5, 35, 0.5),
                fan(6, 0, "Auto", "Low", "Medium", "High"),
                property(7, "temperature:00000020", "float", listOf(-9.9, 99.9, 0.1), "celsius")
                    .copy(access = listOf("read", "notify")),
            ),
            service(7, "indicator-light:00007803", power()),
            service(8, "air-fresh:00007822", power()),
            service(9, "heater:0000782E", power(), targetTemperature(5, 10, 30, 1)),
            service(10, "light:00007802", power()),
        )

        assertEquals(3, widgets.size)
        assertEquals(2, widgets.filterIsInstance<SwitchBar>().single().siid)
        val target = widgets.filterIsInstance<NumberValueController>().single()
        assertEquals(5, target.piid)
        assertEquals(20.5, target.offset(20.0, 1))
        assertEquals(6, widgets.filterIsInstance<FanLevelController>().single().piid)
    }

    @Test
    fun freshAirAndCeilingFansUseTheirOwnLevelLists() {
        val freshAir = load(
            "urn:miot-spec-v2:device:air-fresh:0000A012:htjg-180nr:1:0000D01B",
            service(2, "air-fresh:00007822", power(), fan(4, 1, "Level1", "Level2", "Level3", "Level4", "Level5")),
            service(5, "screen:00007806", power()),
        )
        val ceiling = load(
            "urn:miot-spec-v2:device:ceiling-fan:0000A059:yeelink-vf1:1",
            service(2, "ceiling-fan:00007849", power(), fan(2, 1, "Low", "High")),
        )

        for ((widgets, max) in listOf(freshAir to 5, ceiling to 2)) {
            assertEquals(2, widgets.size)
            assertEquals(2, widgets.filterIsInstance<SwitchBar>().single().siid)
            val fan = widgets.filterIsInstance<FanLevelController>().single()
            assertEquals(max, fan.maxLevel)
            assertFalse(fan.canIncrease)
            fan.increase()
            fan.dispatchProperty(2, fan.piid, 1)
            assertTrue(fan.canIncrease)
            assertFalse(fan.canDecrease)
        }
    }

    @Test
    fun mijiaAcPartner2UsesItsModeListAndSeparateFanControl() {
        val widgets = load(
            "urn:miot-spec-v2:device:air-conditioner:0000A004:lumi-mcn02:1",
            service(
                2, "air-conditioner:0000780F", power(),
                property(2, "mode:00000008", "uint8").copy(valueList = values(0, "Auto", "Cool", "Dry", "Heat", "Fan")),
                targetTemperature(3, 16, 30, 1),
            ),
            service(3, "fan-control:00007809", fan(1, 0, "Auto", "Low", "Medium", "High")),
        )

        assertEquals(setOf(2 to 1), widgets.filterIsInstance<SwitchButton>().single().propertyKeys())
        assertEquals(listOf(0, 1, 2, 3, 4), widgets.filterIsInstance<ModeButton>().map { it.defaultValueOrNull })
        assertEquals(16 to 30, widgets.filterIsInstance<NumberValueController>().single().valueRange)
        val fan = widgets.filterIsInstance<FanLevelController>().single()
        assertEquals(setOf(3 to 1), fan.propertyKeys())
        assertEquals(listOf(0, 1, 2, 3), fan.valueList.map { it.value })
        fan.dispatchProperty(3, 1, 0)
        assertTrue(fan.canIncrease)
        assertFalse(fan.canDecrease)
        fan.dispatchProperty(3, 1, 3)
        assertFalse(fan.canIncrease)
        assertTrue(fan.canDecrease)
    }

    @Test
    fun airConditionerSkipsUnrelatedFansAndWriteOnlyFanLevels() {
        val level = fan(1, 0, "Auto", "Low", "High")
        val widgets = load(
            "urn:miot-spec-v2:device:air-conditioner:0000A004:test-1:1",
            service(2, "air-conditioner:0000780F", power()),
            service(3, "fan-control:00007809", level.copy(access = listOf("write"))),
            service(4, "air-fresh:00007822", level),
        )

        assertTrue(widgets.single() is SwitchButton)
    }

    @Test
    fun airConditionOutletControlsTheAcAndFanWithoutTogglingTheIndicator() {
        val widgets = load(
            "urn:miot-spec-v2:device:air-condition-outlet:0000A045:ykkj-ykkds2:1:0000D01F",
            service(2, "air-condition-outlet:000078A3", power()),
            service(
                3, "air-conditioner:0000780F", targetTemperature(3, 16, 30, 1), power(4),
                property(2, "mode:00000008", "uint8").copy(valueList = values(0, "Auto", "Heat", "Cool", "Dry", "Fan")),
            ),
            service(4, "fan-control:00007809", fan(1, 0, "Auto", "Low", "Medium", "High")),
        )

        assertEquals(3, widgets.size)
        assertEquals(setOf(3 to 4), widgets.filterIsInstance<SwitchButton>().single().propertyKeys())
        assertEquals(setOf(3 to 3), widgets.filterIsInstance<NumberValueController>().single().propertyKeys())
        assertEquals(setOf(4 to 1), widgets.filterIsInstance<FanLevelController>().single().propertyKeys())
    }

    @Test
    fun diffuserUsesOnlyItsOwnPowerAndSkipsWriteOnlySwitches() {
        val urn = "urn:miot-spec-v2:device:diffuser:0000A01E:xiaomi-03wh:1:0000C82B"
        val ambientLight = service(3, "ambient-light:0000789D", power())
        val diffuser = service(2, "diffuser:00007833", power(2))
        val control = load(urn, diffuser, ambientLight).single() as SwitchBar
        assertEquals(setOf(2 to 2), control.propertyKeys())

        val writeOnly = diffuser.copy(properties = listOf(power(2).copy(access = listOf("write"))))
        assertTrue(load(urn, writeOnly, ambientLight).isEmpty())
    }

    @Test
    fun coolerWithOnlyGattModesHasNoCloudControls() {
        val mode = property(1, "mode:00000008", "uint8").copy(
            access = emptyList(),
            gattAccess = listOf("read", "write", "notify"),
            valueList = values(0, "Off", "1", "2", "3", "4", "On"),
        )
        val widgets = load(
            "urn:miot-spec-v2:device:cooler:0000A0DC:zw1688-s1:1",
            service(3, "cooler:00007920", mode),
        )
        assertTrue(widgets.isEmpty())
    }

    @Test
    fun invalidHumidityRangeAndMissingFanLevelsLeaveOnlyThePowerSwitch() {
        val widgets = load(
            "urn:miot-spec-v2:device:humidifier:0000A00E:zjcskj-v1:1:0000D061",
            service(
                2, "humidifier:00007818", power(),
                property(4, "fan-level:00000016", "uint8"),
                property(5, "target-humidity:00000022", "uint8", listOf(40, 90, 0), "percentage"),
            ),
        )
        assertTrue(widgets.single() is SwitchBar)
    }

    private fun load(urn: String, vararg services: SpecAtt.Service) =
        loadDeviceWidgets(SpecAtt("test", services.toList(), urn))

    private fun service(iid: Int, type: String, vararg properties: SpecAtt.Property) = SpecAtt.Service(
        description = type, iid = iid, type = "urn:miot-spec-v2:service:$type", properties = properties.toList(),
    )

    @Test
    fun thermostatCannotControlFloorHeatingOnAnAirConditionerPage() {
        val device = "urn:miot-spec-v2:device:air-conditioner:0000A004:simon-sddn:1"
        val thermostat = service(
            2, "thermostat:0000784A", power(), targetTemperature(2, 16, 30, 1),
            property(3, "temperature:00000020", "float", listOf(0, 50, 0.1), "celsius"),
            fan(4, 0, "Auto", "Low", "High"),
        )
        val reading = load(device, thermostat).single() as ApplianceReading
        assertFalse(reading.allowWrite)
        assertEquals(setOf(2 to 3), reading.propertyKeys())
        val ac = service(3, "air-conditioner:0000780F", power())
        assertTrue(load(device, thermostat, ac).single() is SwitchButton)
    }

    private fun power(iid: Int = 1) = property(iid, "on:00000006", "bool")

    private fun targetTemperature(iid: Int, min: Int, max: Int, step: Number) =
        property(iid, "target-temperature:00000021", "float", listOf(min, max, step), "celsius")

    private fun fan(iid: Int, first: Int, vararg labels: String) =
        property(iid, "fan-level:00000016", "uint8").copy(valueList = values(first, *labels))

    private fun values(first: Int, vararg labels: String) =
        labels.mapIndexed { index, label -> SpecAtt.Property.Value(label, first + index) }

    private fun property(iid: Int, type: String, format: String, range: List<Number>? = null, unit: String? = null) =
        SpecAtt.Property(
            access = listOf("read", "write", "notify"), description = type, format = format, iid = iid,
            type = "urn:miot-spec-v2:property:$type", valueRange = range, unit = unit,
        )
}
