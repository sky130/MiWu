package com.github.miwu.ui.device

import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import miwu.android.R
import miwu.android.wrapper.common.SwitchButtonWrapper
import miwu.android.wrapper.vacuum.DustCollectionButtonWrapper
import miwu.miot.model.spec.SpecAtt
import miwu.support.generated.wrapper.WrapperRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DustCollectionTest {
    @Test
    fun manualCommandsFollowStatusWithoutChangingAutomaticCollection() {
        val status = SpecAtt.Property(
            access = listOf("read", "notify"), description = "Status", format = "uint8", iid = 2,
            type = "urn:miot-spec-v2:property:status:00000007",
            valueList = listOf(SpecAtt.Property.Value("Idle", 1), SpecAtt.Property.Value("DustCollection", 6)),
        )
        val auto = SpecAtt.Property(
            access = listOf("read", "write", "notify"), description = "Auto Dust Arrest", format = "bool", iid = 4,
            type = "urn:miot-spec-v2:property:auto-dust-arrest:000002CB",
        )
        val service = SpecAtt.Service(
            description = "Vacuum Cleaner", iid = 2, type = "urn:miot-spec-v2:service:vacuum-cleaner:00007928",
            properties = listOf(status, auto),
            actions = listOf(
                SpecAtt.Action("Start Dust Arrest", 1, emptyList(), emptyList(), "urn:miot-spec-v2:action:start-dust-arrest:00002873"),
                SpecAtt.Action("Stop Dust Arrest", 2, emptyList(), emptyList(), "urn:miot-spec-v2:action:stop-dust-arrest:00002874"),
            ),
        )
        withMockDevice("urn:miot-spec-v2:device:vacuum-cleaner:0000A06B:xiaomi-g40m:2", service) { device, context ->
            val buttons = buildList {
                device.layout.Body { add(WrapperRegistry.create(context, it)) }
            }
            val manual = buttons.filterIsInstance<DustCollectionButtonWrapper>().single()
            val automatic = buttons.filterIsInstance<SwitchButtonWrapper>().single()
            manual.init()
            automatic.init()
            val label = manual.view.findViewById<TextView>(R.id.desc)
            val labels = Channel<String>(Channel.UNLIMITED)
            val watcher = label.doAfterTextChanged { labels.trySend(it.toString()) }
            suspend fun press(expected: String) {
                assertTrue(manual.onClickView.performClick())
                assertEquals(expected, withTimeout(3_000) { labels.receive() })
                assertEquals(expected, manual.onClickView.contentDescription)
                assertTrue(automatic.onClickView.isSelected)
            }
            try {
                assertEquals("自动集尘", automatic.onClickView.contentDescription)
                assertFalse(automatic.onClickView.isSelected)
                assertTrue(automatic.onClickView.performClick())
                assertEquals("开始集尘", manual.onClickView.contentDescription)
                press("停止集尘")
                press("开始集尘")
            } finally {
                label.removeTextChangedListener(watcher)
                manual.recycler()
                automatic.recycler()
            }
        }
    }
}
