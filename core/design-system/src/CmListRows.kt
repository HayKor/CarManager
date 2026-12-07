package ru.haykor.carmanager.core.designsystem

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.keyboard_arrow_right

val CmSegmentedGap: Dp = ListItemDefaults.SegmentedGap

@Composable
fun cmSegmentedShape(index: Int, count: Int): ListItemShapes =
    ListItemDefaults.segmentedShapes(index = index, count = count)

@Composable
fun cmSegmentShape(index: Int, count: Int): Shape = cmSegmentedShape(index = index, count = count).shape

@Composable
fun <T> CmSegmentedColumn(
    items: List<T>,
    modifier: Modifier = Modifier,
    itemContent: @Composable (item: T, shapes: ListItemShapes) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(CmSegmentedGap),
        modifier = modifier
    ) {
        items.forEachIndexed { index, item ->
            itemContent(item, cmSegmentedShape(index = index, count = items.size))
        }
    }
}

@Composable
fun CmSegmentedColumn(items: List<@Composable (shape: Shape) -> Unit>, modifier: Modifier = Modifier) =
    CmSegmentedColumn(items = items, modifier = modifier) { render, shapes ->
        render(shapes.shape)
    }

/* A row that opens another page */
@Composable
fun CmNavRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shapes: ListItemShapes = ListItemDefaults.shapes(),
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null, // shown before the chevron
    showChevron: Boolean = true,
    content: @Composable () -> Unit
) {
    val spacing = LocalSpacing.current
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        verticalAlignment = Alignment.CenterVertically,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        leadingContent = leadingContent,
        supportingContent = supportingContent,
        trailingContent =
            if (trailingContent != null || showChevron) {
                {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        trailingContent?.invoke()
                        if (showChevron) CmChevron()
                    }
                }
            } else {
                null
            },
        content = content
    )
}

@Composable
private fun CmChevron() = Icon(
    painter = painterResource(Res.drawable.keyboard_arrow_right),
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun CmSectionHeader(text: String, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(
            PaddingValues(start = spacing.lg, end = spacing.lg, top = 18.dp, bottom = spacing.xxs)
        )
    )
}
// TODO: CmSelectionRow, CmSwitchRow, CmSectionHeader when needed,
// ref: [https://github.com/Flow-Tube/Flow/blob/main/app/src/main/java/io/github/aedev/flow/ui/components/shared/FlowListRows.kt]
