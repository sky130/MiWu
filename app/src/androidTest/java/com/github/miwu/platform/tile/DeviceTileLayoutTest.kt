package com.github.miwu.platform.tile

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.wear.protolayout.ActionBuilders.AndroidBooleanExtra
import androidx.wear.protolayout.ActionBuilders.AndroidStringExtra
import androidx.wear.protolayout.ActionBuilders.LaunchAction
import androidx.wear.protolayout.ActionBuilders.LoadAction
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.DpProp
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_NORMAL
import androidx.wear.protolayout.LayoutElementBuilders.Image
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE
import androidx.wear.protolayout.LayoutElementBuilders.Text
import com.github.miwu.R
import com.github.miwu.data.metadata.deviceThumbnail
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.DeviceIconRepository
import java.io.ByteArrayOutputStream
import miwu.support.mock.MockMiotDevice
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTileLayoutTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val spec = "urn:miot-spec-v2:device:light:0000A001:test-1:1"
    private val lamp = MockMiotDevice("卧室吸顶灯", "dummy", "test.light", spec)
    private val loggedIn = LoginState.Success(1)

    private fun body(content: DeviceTileContent, size: Int = 192): Column {
        val screen = DeviceParameters.Builder().setScreenWidthDp(size).setScreenHeightDp(size).build()
        val tile = MiwuTileLayout(context, screen).build(content) as Box
        return tile.contents.single() as Column
    }

    @Test
    fun gridFiltersMockDevicesBeforeLimitingAndKeepsDetailLinks() {
        val devices = (1..5).map { lamp.copy(did = "lamp-$it", specType = spec) }
        for (size in listOf(180, 192, 227)) {
            for (count in 1..5) {
                val content = DeviceTileContent.from(loggedIn, listOf(lamp) + devices.take(count), false, emptyMap())
                val rows = body(content, size).contents.filterIsInstance<Row>()
                val expected = devices.take(minOf(count, 4))
                assertEquals(expected.chunked(2).map { it.size }, rows.map { it.contents.count { cell -> cell is Box } })
                val cards = rows.flatMap { it.contents.filterIsInstance<Box>() }
                cards.zip(expected).forEach { (card, device) ->
                    val action = card.modifiers?.clickable?.onClick as LaunchAction
                    val target = checkNotNull(action.androidActivity)
                    assertEquals("com.github.miwu.ui.device.DeviceActivity", target.className)
                    assertEquals(device.did, (target.keyToExtraMapping["did"] as AndroidStringExtra).value)
                    assertTrue((target.keyToExtraMapping["isFromTile"] as AndroidBooleanExtra).value)
                    assertEquals(device.name, card.modifiers?.semantics?.contentDescription?.value)
                    val column = card.contents.single() as Column
                    val icon = column.contents.first() as Image
                    assertEquals(25f, (icon.width as DpProp).value)
                    assertEquals(25f, (icon.height as DpProp).value)
                    assertEquals(12f, (card.width as DpProp).value - (column.width as DpProp).value, 0.01f)
                    val label = column.contents.last() as Text
                    assertEquals(1, label.maxLines?.value)
                    assertEquals(TEXT_OVERFLOW_ELLIPSIZE, label.overflow?.value)
                }
            }
        }
    }

    @Test
    fun emptyStatesOnlyShowTheLogoAndASmallCenteredLabel() {
        for (size in listOf(180, 192, 227)) {
            val screen = DeviceParameters.Builder().setScreenWidthDp(size).setScreenHeightDp(size)
                .setFontScale(1.3f).build()
            val layout = MiwuTileLayout(context, screen)
            fun checkEmpty(tile: Box) {
                assertNull(tile.modifiers?.clickable)
                val column = tile.contents.single() as Column
                assertTrue((column.width as DpProp).value <= size * 0.65f)
                assertEquals(3, column.contents.size)
                val icon = column.contents.first() as Image
                val expectedSize = if (size < 205) 36f else 40f
                assertEquals(expectedSize, (icon.height as DpProp).value)
                assertEquals(expectedSize, (icon.width as DpProp).value)
                val message = column.contents.last() as Text
                assertTrue(checkNotNull(message.fontStyle?.size?.value) * 1.3f <= 13f)
                assertEquals(FONT_WEIGHT_NORMAL, message.fontStyle?.weight?.value)
                assertNull(message.modifiers?.clickable)
                assertNull(icon.modifiers?.clickable)
            }
            for (login in listOf(LoginState.Loading, LoginState.LoggedOut, loggedIn)) {
                val content = DeviceTileContent.from(login, listOf(lamp), login != loggedIn, emptyMap())
                assertTrue(content.devices.isEmpty())
                checkEmpty(layout.build(content) as Box)
                val resources = content.resources().idToImageMapping
                assertEquals(R.drawable.ic_miwu, resources.values.single().androidResourceByResId?.resourceId)
            }
            for (status in SceneTileStatus.entries.filterNot { it == SceneTileStatus.READY }) {
                checkEmpty(layout.build(SceneTileContent(status = status)) as Box)
            }
        }
    }

    @Test
    fun allFourSlotsRunScenesWithNoNavigationButton() {
        val items = (1..4).map { SceneTileItem("scene-$it", "一键打开所有房间的灯", "click-$it") }
        val content = SceneTileContent(items)
        val screen = DeviceParameters.Builder().setScreenWidthDp(192).setScreenHeightDp(192).build()
        val root = MiwuTileLayout(context, screen).build(content) as Box
        val rows = (root.contents.single() as Column).contents.filterIsInstance<Row>()
        val cards = rows.flatMap { it.contents.filterIsInstance<Box>() }
        assertEquals(4, cards.size)
        items.zip(cards).forEach { (item, card) ->
            val clickable = checkNotNull(card.modifiers?.clickable)
            assertEquals(item.clickId, clickable.id)
            assertTrue(clickable.onClick is LoadAction)
            val icon = (card.contents.single() as Column).contents.first() as Image
            assertEquals(item.imageId, icon.resourceId?.value)
            val label = (card.contents.single() as Column).contents.last() as Text
            assertEquals(1, label.maxLines?.value)
            assertEquals(TEXT_OVERFLOW_ELLIPSIZE, label.overflow?.value)
        }
    }

    @Test
    fun sceneNoticeKeepsTheSameGridAndUsesASeparateFooter() {
        val item = SceneTileItem("1", "晚安", "tap")
        val content = SceneTileContent(listOf(item))
        val screen = DeviceParameters.Builder().setScreenWidthDp(180).setScreenHeightDp(180).build()
        val layout = MiwuTileLayout(context, screen)
        val withNotice = content.copy(notice = SceneResult.SENT)
        val root = layout.build(withNotice) as Box
        val grid = root.contents.first() as Box
        val row = (grid.contents.single() as Column).contents.single() as Row
        val card = row.contents.single() as Box
        assertEquals(item.clickId, card.modifiers?.clickable?.id)
        assertTrue((card.contents.single() as Column).contents.first() is Image)
        val label = (root.contents.last() as Column).contents.first() as Text
        assertEquals(context.getString(R.string.tile_scene_sent), label.text?.value)
        assertEquals(content.resources().version, withNotice.resources().version)
    }

    @Test
    fun scenesUseTheListPlaceholderAndFallbackAndKeepIconsWhenClickIdsChange() {
        val url = "https://example.org/home.png"
        val items = listOf(
            SceneTileItem("1", "回家", "a", url),
            SceneTileItem("2", "回家", "b", "https://example.org/bad.png"),
            SceneTileItem("3", "晚安", "c"),
            SceneTileItem("4", "回家", "d", url),
        )
        val content = SceneTileContent(items)
        val pending = content.resources()
        val initial = pending.idToImageMapping
        assertEquals(R.drawable.ic_miwu_placeholder, initial[items[0].imageId]?.androidResourceByResId?.resourceId)
        assertEquals(R.drawable.ic_miot_scene, initial[items[2].imageId]?.androidResourceByResId?.resourceId)
        val png = byteArrayOf(1, 2, 3)
        val icons = mapOf(url to png, items[1].iconUrl to null)
        val loaded = content.resources(icons)
        assertNotEquals(pending.version, loaded.version)
        val images = loaded.idToImageMapping
        for (item in listOf(items.first(), items.last())) {
            assertArrayEquals(png, images[item.imageId]?.inlineResource?.data)
        }
        assertEquals(R.drawable.ic_miot_scene, images[items[1].imageId]?.androidResourceByResId?.resourceId)
        val refreshed = SceneTileContent(items.map { it.copy(clickId = "new-" + it.clickId) })
        assertEquals(loaded.version, refreshed.resources(icons + (url to png.copyOf())).version)
        val empty = SceneTileContent(status = SceneTileStatus.EMPTY).resources()
        assertEquals(R.drawable.ic_miwu, empty.idToImageMapping["empty"]?.androidResourceByResId?.resourceId)
    }

    @Test
    fun arrivingIconReplacesFallbackAndKeepsVersionStableForIdenticalPngs() {
        fun content(icons: Map<String, ByteArray>) =
            DeviceTileContent.from(loggedIn, listOf(lamp, lamp.copy(did = "second")), true, icons)

        val before = content(emptyMap())
        val fallback = before.resources().idToImageMapping.values.single()
        assertEquals(R.drawable.ic_brightness, fallback.androidResourceByResId?.resourceId)
        assertNull(deviceThumbnail(byteArrayOf(0, 1)))
        val data = ByteArrayOutputStream()
        Bitmap.createBitmap(256, 128, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, data)
        val png = checkNotNull(deviceThumbnail(data.toByteArray()))
        val after = content(mapOf(lamp.model to png))
        assertNotEquals(before.version, after.version)
        assertEquals(after.version, content(mapOf(lamp.model to png.copyOf())).version)
        val inline = checkNotNull(after.resources().idToImageMapping.values.single().inlineResource)
        assertEquals(DeviceIconRepository.ICON_SIZE_PX, inline.widthPx)
        assertArrayEquals(png, inline.data)
    }
}
