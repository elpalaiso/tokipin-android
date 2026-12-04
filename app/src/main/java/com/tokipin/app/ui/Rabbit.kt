package com.tokipin.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import com.tokipin.app.rules.ThemeRules

/**
 * The glass rabbit (Figma 711:347 · 유리 토끼 · 담백 · 얼굴 또렷; Native UX v0.10 `theme.rabbit`): it
 * rises from the bottom-right corner, long left ear and folded right ear, two small eyes and a dot
 * nose. The body is rabbit.light → rabbit.dark at 62 % with a thin light rim and a sheen at the
 * top left; eyes and nose are rabbit.eye. At [ThemeRules.RABBIT_SILHOUETTE_MAX] dp high or less it
 * is the flat folded-ear silhouette in text.primary (Figma 700:14), with the eyes cut out.
 *
 * Drawn in the design's 228.24 × 172.12 box, scaled to the width it is given; give it that aspect.
 */
@Composable
fun GlassRabbit(modifier: Modifier = Modifier, palette: TkPalette = TkTheme.palette) {
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val s = size.width / RabbitArt.WIDTH
        val silhouette = ThemeRules.rabbitIsSilhouette(size.height.toDp().value)
        scale(s, s, pivot = Offset.Zero) {
            if (silhouette) drawSilhouette(palette.textPrimary) else drawGlass(palette)
        }
    }
}

/** Path data exported from Figma (711:347 and 700:14), in the 228.24 × 172.12 box. */
internal object RabbitArt {
    const val WIDTH = 228.24f
    const val HEIGHT = 172.12f

    private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

    val body = path(
        "M68.96 17.801C68.96 5.72108 75.3599 -0.639646 83.8799 0.0402832C97.3999 0.760283 106.64 15.6807 110.92 33.4407" +
            "C115.2 48.4006 121.6 72.5604 120.16 83.2405C119.644 88.8316 116.579 92.244 111.997 96.012" +
            "C120.538 94.9285 127.909 94.6008 133.68 94.6008C138.886 94.6008 144.093 95.0485 149.267 95.9075" +
            "C146.104 92.9286 144.171 89.2382 143.6 86.0002C142.4 68.0002 147.999 47.9997 158.399 38.3997" +
            "C166.399 31.1997 179.999 32.0002 186.399 40.8C191.999 48.8 190.399 64.0002 186.399 76.0002" +
            "C183.565 85.2127 177.591 97.5611 167.923 100.818C190.498 108.963 211.598 124.652 228.24 145.12" +
            "V172.12H0C13.4208 140.978 52.9705 105.593 98.2402 98.2561C92.9782 94.6733 88.9869 87.9697 86.04 82.5208" +
            "C80.3201 71.8408 75.3598 54.081 71.7998 39.8411C69.6798 31.3213 68.2401 23.521 68.96 17.801Z",
    )
    val foldedEar = path(
        "M158.4 38.3998C165.2 27.9998 182 25.5998 195.2 33.5998C209.6 42.3998 220 60.7998 219.2 75.9998" +
            "C218.8 85.5998 211.2 89.5998 203.6 84.7998C189.6 75.9998 171.2 58.3998 158.4 38.3998Z",
    )

    // The flat silhouette (700:14): long ear, ear stub, head and body; the folded ear on top.
    val flatParts = listOf(
        path(
            "M68.96 17.7996C68.96 5.71965 75.36 -0.640355 83.88 0.0396455C97.4 0.759645 106.64 15.6796 110.92 33.4396" +
                "C115.2 48.3996 121.6 72.5596 120.16 83.2396C119.44 91.0396 113.76 94.5996 105.92 100.8" +
                "C96.68 100.8 90.28 90.3596 86.04 82.5196C80.32 71.8396 75.36 54.0796 71.8 39.8396" +
                "C69.68 31.3196 68.24 23.5196 68.96 17.7996Z",
        ),
        path(
            "M143.6 86C142.4 68 148 48 158.4 38.4C166.4 31.2 180 32 186.4 40.8C192 48.8 190.4 64 186.4 76" +
                "C183.2 86.4 176 100.8 164 101.6C152 101.6 144.8 92.8 143.6 86Z",
        ),
        path(
            "M0 172.12C13.48 140.84 53.32 105.28 98.84 98.1596C113.04 95.3196 125.12 94.5996 133.68 94.5996" +
                "C168.52 94.5996 203.36 114.52 228.24 145.12V172.12H0Z",
        ),
        foldedEar,
    )

    val eyes = listOf(Offset(90.4f, 129.6f), Offset(160.4f, 129.6f))
    const val EYE_RADIUS = 6.4f
    val nose = Offset(125.4f, 142.4f)
    const val NOSE_RADIUS = 3.6f
    val flatEyes = listOf(Offset(94.4f, 130.52f), Offset(156.44f, 130.52f))
    const val FLAT_EYE_RADIUS = 9.04f
}

private val rimBody = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.9f), 0.6f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0.405f),
    start = Offset(51.63f, -2.66f), end = Offset(126.7f, 166.54f),
)
private val sheenBody = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.9f), 0.55f to Color.White.copy(alpha = 0f),
    start = Offset(31.95f, 3.43f), end = Offset(124.16f, 166.45f),
)
private val rimEar = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.9f), 0.6f to Color.White.copy(alpha = 0.2f), 1f to Color.White.copy(alpha = 0.405f),
    start = Offset(172.16f, 27.94f), end = Offset(201.27f, 79.85f),
)
private val sheenEar = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.9f), 0.55f to Color.White.copy(alpha = 0f),
    start = Offset(166.92f, 30f), end = Offset(201.22f, 77.97f),
)

private fun DrawScope.drawGlass(p: TkPalette) {
    val body = RabbitArt.body
    val ear = RabbitArt.foldedEar
    // Body: tone gradient at 62 %, a white sheen from the top left, a thin rim inside the edge.
    drawPath(body, Brush.verticalGradient(listOf(p.rabbitLight, p.rabbitDark), 0f, RabbitArt.HEIGHT), alpha = ThemeRules.RABBIT_BODY_OPACITY)
    drawPath(body, sheenBody, alpha = 0.5f)
    clipPath(body) { drawPath(body, rimBody, style = Stroke(width = 3.6f)) }

    // The ear's soft shadow on the head (the design's drop shadow, without the blur).
    translate(-1.2f, 4f) { drawPath(ear, Color.Black, alpha = 0.12f) }
    drawPath(ear, Brush.verticalGradient(listOf(p.rabbitLight, p.rabbitDark), 28.84f, 86.83f), alpha = 0.6f)
    drawPath(ear, sheenEar, alpha = 0.55f)
    clipPath(ear) { drawPath(ear, rimEar, style = Stroke(width = 3.2f)) }

    // Blurred highlights: on the long ear and over the left cheek.
    softOval(Offset(90.29f, 28.05f), 5.2f, 17.6f, -14f, 0.5f)
    softOval(Offset(80.61f, 109.03f), 27.5f, 6.4f, -18f, 0.3f)

    RabbitArt.eyes.forEach { drawCircle(p.rabbitEye, RabbitArt.EYE_RADIUS, it) }
    drawCircle(p.rabbitEye, RabbitArt.NOSE_RADIUS, RabbitArt.nose, alpha = 0.85f)
}

/** A white oval fading out towards its edge, [degrees] turned about its centre. */
private fun DrawScope.softOval(center: Offset, rx: Float, ry: Float, degrees: Float, alpha: Float) {
    rotate(degrees, pivot = center) {
        scale(rx / ry, 1f, pivot = center) {
            drawCircle(
                Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, ry * 1.25f),
                radius = ry * 1.25f, center = center, alpha = alpha,
            )
        }
    }
}

private fun DrawScope.drawSilhouette(color: Color) {
    RabbitArt.flatParts.forEach { drawPath(it, color) }
    // One colour: the eyes are holes (the layer is offscreen, so Clear cuts through the rabbit only).
    RabbitArt.flatEyes.forEach { drawCircle(Color.Black, RabbitArt.FLAT_EYE_RADIUS, it, blendMode = BlendMode.Clear) }
}
