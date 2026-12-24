package com.github.miwu.ui.device

import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import miwu.android.R
import miwu.android.wrapper.media.MediaPlayingStateWrapper
import miwu.android.wrapper.media.MediaRemoteButtonWrapper
import miwu.miot.model.spec.SpecAtt
import miwu.support.generated.wrapper.WrapperRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaPlaybackTest {
    @Test
    fun speakerButtonsUpdateThePlaybackHeaderFromMockReadback() {
        val state = SpecAtt.Property(
            access = listOf("read", "notify"), description = "Playing State", format = "uint8", iid = 1,
            type = "urn:miot-spec-v2:property:playing-state:00000041",
            valueList = listOf("Stop", "Playing", "Pause").mapIndexed { value, name ->
                SpecAtt.Property.Value(name, value)
            },
        )
        fun action(id: Int, name: String, code: String) =
            SpecAtt.Action(name, id, emptyList(), emptyList(), "urn:miot-spec-v2:action:$name:$code")

        val service = SpecAtt.Service(
            description = "Play Control", iid = 3, type = "urn:miot-spec-v2:service:play-control:0000781D",
            properties = listOf(state),
            actions = listOf(
                action(2, "play", "0000280B"), action(3, "pause", "0000280C"),
                action(5, "previous", "0000280E"), action(6, "next", "0000280F"),
            ),
        )
        withMockDevice("urn:miot-spec-v2:device:speaker:0000A015:xiaomi-qh2p:1", service) { device, context ->
            val header = buildList {
                device.layout.Header { add(WrapperRegistry.create(context, it)) }
            }.single() as MediaPlayingStateWrapper
            val buttons = buildList {
                device.layout.Body { add(WrapperRegistry.create(context, it) as MediaRemoteButtonWrapper) }
            }
            header.init()
            buttons.forEach { it.init() }
            val title = header.view.findViewById<TextView>(R.id.title)
            val states = Channel<String>(Channel.UNLIMITED)
            val watcher = title.doAfterTextChanged { states.trySend(it.toString()) }
            suspend fun press(label: String, expected: String) {
                val button = buttons.single { it.onClickView.contentDescription == label }
                assertTrue(button.onClickView.performClick())
                assertEquals(label, expected, withTimeout(3_000) { states.receive() })
            }
            try {
                assertEquals("停止", title.text.toString())
                press("播放", "播放中")
                press("暂停", "暂停")
                press("上一首", "播放中")
                press("暂停", "暂停")
                press("下一首", "播放中")
            } finally {
                title.removeTextChangedListener(watcher)
                header.recycler()
                buttons.forEach { it.recycler() }
            }
        }
    }
}
