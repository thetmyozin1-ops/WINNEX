package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CondensedDisplayStyle
import com.example.ui.theme.WinnexThemeTokens

/**
 * Sharp angled shield/chevron emblem with stylized goal-post and football mark.
 */
@Composable
fun WinnexEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    accentColor: Color = WinnexThemeTokens.colors.oddsHighlight,
    inkColor: Color = MaterialTheme.colorScheme.onSurface,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val shield = Path().apply {
            moveTo(w * 0.5f, h * 0.04f)
            lineTo(w * 0.94f, h * 0.22f)
            lineTo(w * 0.86f, h * 0.70f)
            lineTo(w * 0.5f, h * 0.96f)
            lineTo(w * 0.14f, h * 0.70f)
            lineTo(w * 0.06f, h * 0.22f)
            close()
        }
        drawPath(path = shield, color = surfaceColor)
        drawPath(
            path = shield,
            color = accentColor,
            style = Stroke(width = w * 0.075f, join = StrokeJoin.Miter),
        )

        // Inner chevron goalpost frame
        val goal = Path().apply {
            moveTo(w * 0.28f, h * 0.72f)
            lineTo(w * 0.28f, h * 0.48f)
            lineTo(w * 0.72f, h * 0.48f)
            lineTo(w * 0.72f, h * 0.72f)
        }
        drawPath(
            path = goal,
            color = inkColor,
            style = Stroke(width = w * 0.065f, cap = StrokeCap.Square, join = StrokeJoin.Miter),
        )

        // Angled chevron accent under goal
        val chevron = Path().apply {
            moveTo(w * 0.32f, h * 0.74f)
            lineTo(w * 0.5f, h * 0.84f)
            lineTo(w * 0.68f, h * 0.74f)
        }
        drawPath(
            path = chevron,
            color = accentColor,
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Stylized round football silhouette
        drawCircle(
            color = inkColor,
            radius = w * 0.14f,
            center = Offset(w * 0.5f, h * 0.34f),
        )
        drawCircle(
            color = surfaceColor,
            radius = w * 0.052f,
            center = Offset(w * 0.5f, h * 0.34f),
        )
        // Crossbar tick
        drawRect(
            color = accentColor,
            topLeft = Offset(w * 0.28f, h * 0.455f),
            size = Size(w * 0.44f, h * 0.045f),
        )
    }
}

@Composable
fun WinnexWordmark(
    modifier: Modifier = Modifier,
    emblemSize: Dp = 30.dp,
    fontSize: TextUnit = 24.sp,
) {
    val accent = WinnexThemeTokens.colors.oddsHighlight
    val primaryInk = MaterialTheme.colorScheme.onSurface
    val prefix = stringResource(R.string.brand_prefix)
    val suffix = stringResource(R.string.brand_suffix)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WinnexEmblem(size = emblemSize, accentColor = accent, inkColor = primaryInk)
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = primaryInk)) { append(prefix) }
                withStyle(SpanStyle(color = accent)) { append(suffix) }
            },
            style = CondensedDisplayStyle.copy(fontSize = fontSize),
            maxLines = 1,
        )
    }
}
