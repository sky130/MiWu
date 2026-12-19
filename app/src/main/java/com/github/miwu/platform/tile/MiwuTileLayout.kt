package com.github.miwu.platform.tile

import android.content.ComponentName
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.wear.protolayout.ActionBuilders.LoadAction
import androidx.wear.protolayout.ActionBuilders.booleanExtra
import androidx.wear.protolayout.ActionBuilders.launchAction
import androidx.wear.protolayout.ActionBuilders.stringExtra
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.ColorFilter
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_BOLD
import androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_NORMAL
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.Image
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.TEXT_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM
import androidx.wear.protolayout.ModifiersBuilders.Background
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Corner
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ModifiersBuilders.SEMANTICS_ROLE_BUTTON
import androidx.wear.protolayout.ModifiersBuilders.Semantics
import androidx.wear.protolayout.ResourceBuilders.AndroidImageResourceByResId
import androidx.wear.protolayout.ResourceBuilders.ImageResource
import androidx.wear.protolayout.ResourceBuilders.InlineImageResource
import com.github.miwu.R
import com.github.miwu.domain.repository.DeviceIconRepository

internal fun tileDrawable(@DrawableRes id: Int) = ImageResource.Builder()
    .setAndroidResourceByResId(AndroidImageResourceByResId.Builder().setResourceId(id).build())
    .build()

internal fun tilePng(png: ByteArray) = ImageResource.Builder()
    .setInlineResource(
        InlineImageResource.Builder()
            .setData(png)
            .setWidthPx(DeviceIconRepository.ICON_SIZE_PX)
            .setHeightPx(DeviceIconRepository.ICON_SIZE_PX)
            .build()
    )
    .build()

internal class MiwuTileLayout(private val context: Context, screen: DeviceParameters) {
    private val diameter = minOf(screen.screenWidthDp, screen.screenHeightDp)
        .takeIf { it > 0 }?.toFloat() ?: 192f
    private val compact = diameter < 205f
    private val gridWidth = diameter * 0.74f
    private val height = diameter * 0.32f
    private val gap = 6f
    private val fontScale = screen.fontScale.coerceAtLeast(1f)

    private class Card(
        val name: String,
        val imageId: String,
        val click: Clickable,
        val tint: Int? = null,
        val description: String = name,
    )

    fun build(content: DeviceTileContent): LayoutElement {
        if (content.devices.isEmpty()) return emptyState(content.emptyMessage)
        return grid(content.devices.map { device ->
            val action = launchAction(
                ComponentName(context.packageName, "com.github.miwu.ui.device.DeviceActivity"),
                mapOf("did" to stringExtra(device.did), "isFromTile" to booleanExtra(true)),
            )
            Card(
                device.name,
                device.imageId,
                Clickable.Builder().setId(device.did).setOnClick(action).build(),
                tint = if (device.image == null) 0xFFBDBDBD.toInt() else null,
            )
        })
    }

    fun build(content: SceneTileContent): LayoutElement {
        val message = when (content.status) {
            SceneTileStatus.LOADING -> R.string.loading
            SceneTileStatus.LOGIN_REQUIRED -> R.string.tile_login_required
            SceneTileStatus.ERROR -> R.string.tile_scene_failed
            SceneTileStatus.EMPTY -> R.string.tile_scene_empty
            SceneTileStatus.READY -> null
        }
        if (message != null) return emptyState(message)
        val cards = content.items.map { item ->
            val name = item.name.ifBlank { context.getString(R.string.scene) }
            Card(
                name,
                item.imageId,
                Clickable.Builder().setId(item.clickId).setOnClick(LoadAction.Builder().build()).build(),
                description = context.getString(R.string.tile_run_scene, name),
            )
        }
        val grid = grid(cards)
        val notice = content.notice ?: return grid
        val labelSize = minOf(if (compact) 10f else 11f, 12f / fontScale)
        val label = text(context.getString(notice.message), labelSize, bold = false)
        val footer = Column.Builder()
            .addContent(label)
            .addContent(Spacer.Builder().setHeight(dp(if (compact) 9f else 11f)).build())
            .build()
        return Box.Builder().setWidth(expand()).setHeight(expand())
            .setVerticalAlignment(VERTICAL_ALIGN_BOTTOM)
            .addContent(grid)
            .addContent(footer)
            .build()
    }

    private fun grid(cards: List<Card>): Box {
        val grid = Column.Builder()
        cards.chunked(2).forEachIndexed { index, items ->
            if (index > 0) grid.addContent(Spacer.Builder().setHeight(dp(gap)).build())
            val row = Row.Builder()
            items.forEachIndexed { column, item ->
                if (column > 0) row.addContent(Spacer.Builder().setWidth(dp(gap)).build())
                row.addContent(card(item, cards.size == 1))
            }
            grid.addContent(row.build())
        }
        return centered(grid.build())
    }

    private fun centered(body: LayoutElement) =
        Box.Builder().setWidth(expand()).setHeight(expand()).addContent(body).build()

    private fun card(item: Card, single: Boolean): Box {
        val cardWidth = if (single) diameter * 0.5f else (gridWidth - gap) / 2
        val cardHeight = if (single) diameter * 0.42f else height
        val labelWidth = cardWidth - 12f
        // Leave 6 dp on each side, even for four full-width characters on a small watch.
        val textSize = minOf(if (compact && !single) 11f else 12f, (labelWidth - 2f) / (4 * fontScale))
        val body = Column.Builder()
            .setWidth(dp(labelWidth))
            .addContent(image(item.imageId, 25f, item.tint))
            .addContent(Spacer.Builder().setHeight(dp(5f)).build())
            .addContent(text(item.name, textSize))
            .build()
        return Box.Builder()
            .setWidth(dp(cardWidth))
            .setHeight(dp(cardHeight))
            .setModifiers(modifiers(item.description, item.click))
            .addContent(body)
            .build()
    }

    private fun emptyState(@StringRes message: Int): Box {
        val iconSize = if (compact) 36f else 40f
        val textSize = minOf(if (compact) 11f else 12f, 13f / fontScale)
        return centered(
            Column.Builder()
                .setWidth(dp(diameter * 0.64f))
                .addContent(image("empty", iconSize))
                .addContent(Spacer.Builder().setHeight(dp(10f)).build())
                .addContent(text(context.getString(message), textSize, bold = false))
                .build()
        )
    }

    private fun modifiers(name: String, click: Clickable) = Modifiers.Builder()
        .setClickable(click)
        .setSemantics(Semantics.Builder().setRole(SEMANTICS_ROLE_BUTTON).setContentDescription(name).build())
        .setBackground(
            Background.Builder()
                .setColor(argb(0xFF202020.toInt()))
                .setCorner(Corner.Builder().setRadius(dp(15f)).build())
                .build()
        )
        .build()

    // Release uses ProtoLayout 1.3. The newer image constructor is only in the debug tooling.
    @Suppress("DEPRECATION")
    private fun image(id: String, size: Float, tint: Int? = null) = Image.Builder()
        .setResourceId(id)
        .setWidth(dp(size))
        .setHeight(dp(size))
        .apply { if (tint != null) setColorFilter(ColorFilter.Builder().setTint(argb(tint)).build()) }
        .build()

    private fun text(value: String, size: Float, bold: Boolean = true) = Text.Builder()
        .setText(value.replace('\n', ' ').replace('\r', ' '))
        .setFontStyle(
            FontStyle.Builder()
                .setSize(sp(size))
                .setColor(argb(0xFFFFFFFF.toInt()))
                .setWeight(if (bold) FONT_WEIGHT_BOLD else FONT_WEIGHT_NORMAL)
                .build()
        )
        .setMaxLines(1)
        .setMultilineAlignment(TEXT_ALIGN_CENTER)
        .setLineHeight(sp(size + 2f))
        .setOverflow(TEXT_OVERFLOW_ELLIPSIZE)
        .build()
}
