package miwu.device

import miwu.annotation.Device
import miwu.annotation.Mock
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.mock.VacuumMockClient
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.DustCollectionButton
import miwu.widget.FilterLifeReading
import miwu.widget.StatusText
import miwu.widget.SwitchButton
import miwu.widget.VacuumButton

@Device("vacuum")
@Mock(VacuumMockClient::class)
@DeviceServices("battery")
@Widgets(
    ApplianceReading::class,
    VacuumButton::class,
    StatusText::class,
)
class Vacuum : MiwuDevice()

@Device("vacuum-cleaner")
@Mock(VacuumMockClient::class)
@DeviceServices("battery", "filter")
@Widgets(
    ApplianceReading::class,
    DustCollectionButton::class,
    SwitchButton::class,
    FilterLifeReading::class,
)
class VacuumCleaner : MiwuDevice()
