package blog.lucapranay.quickideas.tile

import android.content.ComponentName
import androidx.wear.protolayout.ActionBuilders.launchAction
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography.BODY_LARGE
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.tile
import blog.lucapranay.quickideas.record.RecordActivity

/** One swipe from the watch face: a Record button that opens the record screen, which starts at once. */
class RecordTileService : Material3TileService() {

    override suspend fun MaterialScope.tileResponse(requestParams: TileRequest): Tile =
        tile(
            timeline = Timeline.fromLayoutElement(
                primaryLayout(
                    mainSlot = { text("Quick idea".layoutString, typography = BODY_LARGE) },
                    bottomSlot = {
                        textEdgeButton(
                            onClick = clickable(
                                action = launchAction(ComponentName(this@RecordTileService, RecordActivity::class.java)),
                            ),
                        ) { text("Record".layoutString) }
                    },
                ),
            ),
        )
}
