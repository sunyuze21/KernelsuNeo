package me.weishu.kernelsu.ui.theme

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeCmf
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant

@Immutable
data class ColorButtonPalette(
    val surfaceContainer: Color,
    val primaryContainer: Color,
    val tertiaryContainer: Color,
    val primary: Color,
    val onPrimary: Color,
)

fun ColorScheme.toColorButtonPalette(): ColorButtonPalette = ColorButtonPalette(
    surfaceContainer = surfaceContainer,
    primaryContainer = primaryContainer,
    tertiaryContainer = tertiaryContainer,
    primary = primary,
    onPrimary = onPrimary,
)

fun resolveDefaultSeedColor(context: Context, isDark: Boolean): Color =
    (if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary

private fun createDynamicScheme(
    seedColor: Color,
    isDark: Boolean,
    style: PaletteStyle,
    specVersion: ColorSpec.SpecVersion,
): DynamicScheme {
    val seed = listOf(Hct.fromInt(seedColor.toArgb()))
    return when (style) {
        PaletteStyle.Neutral -> SchemeNeutral(seed, isDark, 0.0, specVersion)
        PaletteStyle.TonalSpot -> SchemeTonalSpot(seed, isDark, 0.0, specVersion)
        PaletteStyle.Vibrant -> SchemeVibrant(seed, isDark, 0.0, specVersion)
        PaletteStyle.Expressive -> SchemeExpressive(seed, isDark, 0.0, specVersion)
        PaletteStyle.Rainbow -> SchemeRainbow(seed, isDark, 0.0, specVersion)
        PaletteStyle.FruitSalad -> SchemeFruitSalad(seed, isDark, 0.0, specVersion)
        PaletteStyle.Monochrome -> SchemeMonochrome(seed, isDark, 0.0, specVersion)
        PaletteStyle.Fidelity -> SchemeFidelity(seed, isDark, 0.0, specVersion)
        PaletteStyle.Content -> SchemeContent(seed, isDark, 0.0, specVersion)
        PaletteStyle.Cmf -> SchemeCmf(seed, isDark, 0.0, specVersion)
    }
}

fun computeColorButtonPalette(
    seedColor: Color,
    isDark: Boolean,
    isAmoled: Boolean,
    paletteStyle: PaletteStyle,
    colorSpec: ColorSpec.SpecVersion,
): ColorButtonPalette {
    val scheme = createDynamicScheme(
        seedColor = seedColor,
        isDark = isDark,
        style = paletteStyle,
        specVersion = colorSpec.effectiveFor(paletteStyle),
    )
    return ColorButtonPalette(
        surfaceContainer = if (isAmoled) Color.Black else Color(scheme.surfaceContainer),
        primaryContainer = Color(scheme.primaryContainer),
        tertiaryContainer = Color(scheme.tertiaryContainer),
        primary = Color(scheme.primary),
        onPrimary = Color(scheme.onPrimary),
    )
}

/**
 * 将配色方案中的表面色系替换为纯黑，用于 AMOLED 省电模式。
 *
 * 仅覆盖背景/表面槽位，主色与前景色保持不变，以保证对比度仍符合原方案。
 */
fun ColorScheme.amoledBackground(amoled: Boolean): ColorScheme =
    if (!amoled) this
    else copy(
        background = Color.Black,
        onBackground = Color.White,
        surface = Color.Black,
        onSurface = Color.White,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color.Black,
        surfaceContainerHighest = Color.Black,
    )

/**
 * 基于种子色生成 Material3 配色方案，并在内部处理动态取色与 AMOLED 适配。
 *
 * [seedColor] 传 Color.Unspecified 时改为读取系统动态主色（Monet）；
 * 结果通过 rememberDynamicColorScheme 缓存，相同输入不会重复计算调色板。
 */
@Composable
fun rememberKernelSUColorScheme(
    seedColor: Color,
    isDark: Boolean,
    isAmoled: Boolean,
    paletteStyle: PaletteStyle,
    colorSpec: ColorSpec.SpecVersion,
): ColorScheme {
    val context = LocalContext.current
    // 未指定强调色时用系统动态主色作种子，保证与其他应用配色一致
    val seed = if (seedColor == Color.Unspecified) {
        remember(context, isDark) { resolveDefaultSeedColor(context, isDark) }
    } else {
        seedColor
    }
    return rememberDynamicColorScheme(
        seedColor = seed,
        isDark = isDark,
        style = paletteStyle,
        // 规范需与风格匹配，否则 materialkolor 会产出错误色调
        specVersion = colorSpec.effectiveFor(paletteStyle),
    ).amoledBackground(isAmoled)
}

/**
 * 为配色方案中的每个颜色槽位套上弹簧动画，使主题切换平滑过渡。
 *
 * 该函数会为约 50 个槽位各创建一个动画，调用方应只在主题根节点使用一次，
 * 避免在频繁重组的子树中重复创建动画状态。
 */
@Composable
private fun rememberDynamicColorScheme(
    seedColor: Color,
    isDark: Boolean,
    style: PaletteStyle,
    specVersion: ColorSpec.SpecVersion,
): ColorScheme = remember(seedColor, isDark, style, specVersion) {
    val scheme = createDynamicScheme(seedColor, isDark, style, specVersion)
    ColorScheme(
        primary = Color(scheme.primary),
        onPrimary = Color(scheme.onPrimary),
        primaryContainer = Color(scheme.primaryContainer),
        onPrimaryContainer = Color(scheme.onPrimaryContainer),
        inversePrimary = Color(scheme.inversePrimary),
        secondary = Color(scheme.secondary),
        onSecondary = Color(scheme.onSecondary),
        secondaryContainer = Color(scheme.secondaryContainer),
        onSecondaryContainer = Color(scheme.onSecondaryContainer),
        tertiary = Color(scheme.tertiary),
        onTertiary = Color(scheme.onTertiary),
        tertiaryContainer = Color(scheme.tertiaryContainer),
        onTertiaryContainer = Color(scheme.onTertiaryContainer),
        background = Color(scheme.background),
        onBackground = Color(scheme.onBackground),
        surface = Color(scheme.surface),
        onSurface = Color(scheme.onSurface),
        surfaceVariant = Color(scheme.surfaceVariant),
        onSurfaceVariant = Color(scheme.onSurfaceVariant),
        surfaceTint = Color(scheme.surfaceTint),
        inverseSurface = Color(scheme.inverseSurface),
        inverseOnSurface = Color(scheme.inverseOnSurface),
        error = Color(scheme.error),
        onError = Color(scheme.onError),
        errorContainer = Color(scheme.errorContainer),
        onErrorContainer = Color(scheme.onErrorContainer),
        outline = Color(scheme.outline),
        outlineVariant = Color(scheme.outlineVariant),
        scrim = Color(scheme.scrim),
        surfaceBright = Color(scheme.surfaceBright),
        surfaceDim = Color(scheme.surfaceDim),
        surfaceContainer = Color(scheme.surfaceContainer),
        surfaceContainerHigh = Color(scheme.surfaceContainerHigh),
        surfaceContainerHighest = Color(scheme.surfaceContainerHighest),
        surfaceContainerLow = Color(scheme.surfaceContainerLow),
        surfaceContainerLowest = Color(scheme.surfaceContainerLowest),
        primaryFixed = Color(scheme.primaryFixed),
        primaryFixedDim = Color(scheme.primaryFixedDim),
        onPrimaryFixed = Color(scheme.onPrimaryFixed),
        onPrimaryFixedVariant = Color(scheme.onPrimaryFixedVariant),
        secondaryFixed = Color(scheme.secondaryFixed),
        secondaryFixedDim = Color(scheme.secondaryFixedDim),
        onSecondaryFixed = Color(scheme.onSecondaryFixed),
        onSecondaryFixedVariant = Color(scheme.onSecondaryFixedVariant),
        tertiaryFixed = Color(scheme.tertiaryFixed),
        tertiaryFixedDim = Color(scheme.tertiaryFixedDim),
        onTertiaryFixed = Color(scheme.onTertiaryFixed),
        onTertiaryFixedVariant = Color(scheme.onTertiaryFixedVariant),
    )
}

@Composable
fun ColorScheme.animateAsState(): ColorScheme {
    // 局部辅助函数，统一所有槽位的动画参数，避免逐个配置造成不一致
    @Composable
    fun animateColor(color: Color): Color = animateColorAsState(
        targetValue = color,
        animationSpec = spring(),
        label = "theme_color_animation"
    ).value

    return ColorScheme(
        primary = animateColor(primary),
        onPrimary = animateColor(onPrimary),
        primaryContainer = animateColor(primaryContainer),
        onPrimaryContainer = animateColor(onPrimaryContainer),
        inversePrimary = animateColor(inversePrimary),
        secondary = animateColor(secondary),
        onSecondary = animateColor(onSecondary),
        secondaryContainer = animateColor(secondaryContainer),
        onSecondaryContainer = animateColor(onSecondaryContainer),
        tertiary = animateColor(tertiary),
        onTertiary = animateColor(onTertiary),
        tertiaryContainer = animateColor(tertiaryContainer),
        onTertiaryContainer = animateColor(onTertiaryContainer),
        background = animateColor(background),
        onBackground = animateColor(onBackground),
        surface = animateColor(surface),
        onSurface = animateColor(onSurface),
        surfaceVariant = animateColor(surfaceVariant),
        onSurfaceVariant = animateColor(onSurfaceVariant),
        surfaceTint = animateColor(surfaceTint),
        inverseSurface = animateColor(inverseSurface),
        inverseOnSurface = animateColor(inverseOnSurface),
        error = animateColor(error),
        onError = animateColor(onError),
        errorContainer = animateColor(errorContainer),
        onErrorContainer = animateColor(onErrorContainer),
        outline = animateColor(outline),
        outlineVariant = animateColor(outlineVariant),
        scrim = animateColor(scrim),
        surfaceBright = animateColor(surfaceBright),
        surfaceDim = animateColor(surfaceDim),
        surfaceContainer = animateColor(surfaceContainer),
        surfaceContainerHigh = animateColor(surfaceContainerHigh),
        surfaceContainerHighest = animateColor(surfaceContainerHighest),
        surfaceContainerLow = animateColor(surfaceContainerLow),
        surfaceContainerLowest = animateColor(surfaceContainerLowest),

        primaryFixed = animateColor(primaryFixed),
        primaryFixedDim = animateColor(primaryFixedDim),
        onPrimaryFixed = animateColor(onPrimaryFixed),
        onPrimaryFixedVariant = animateColor(onPrimaryFixedVariant),
        secondaryFixed = animateColor(secondaryFixed),
        secondaryFixedDim = animateColor(secondaryFixedDim),
        onSecondaryFixed = animateColor(onSecondaryFixed),
        onSecondaryFixedVariant = animateColor(onSecondaryFixedVariant),
        tertiaryFixed = animateColor(tertiaryFixed),
        tertiaryFixedDim = animateColor(tertiaryFixedDim),
        onTertiaryFixed = animateColor(onTertiaryFixed),
        onTertiaryFixedVariant = animateColor(onTertiaryFixedVariant)
    )
}