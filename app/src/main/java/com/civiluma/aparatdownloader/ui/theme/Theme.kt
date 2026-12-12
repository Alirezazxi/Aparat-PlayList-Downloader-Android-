package com.civiluma.aparatdownloader.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.civiluma.aparatdownloader.model.AppFontChoice

object BrandColors {
    // Ivory Light (Default)
    val DeepNavy = Color(0xFF101B2B)
    val NavySoft = Color(0xFF1B2A40)
    val ChampagneGold = Color(0xFFC5A46D)
    val GoldDark = Color(0xFF8C6D3B)
    val GoldDeep = Color(0xFF6E542B)
    val Ivory = Color(0xFFF4F1E9)
    val IvoryLight = Color(0xFFFAF8F3)
    val CardWhite = Color(0xFFFFFFFF)
    val SilverBorder = Color(0xFFD9DDE2)
    val StrongBorder = Color(0xFFB8BEC8)
    val MutedLight = Color(0xFF566070)
    val Success = Color(0xFF15803D)
    val Error = Color(0xFFB91C1C)
    val Warning = Color(0xFFB45309)

    // Midnight Navy Dark
    val DarkCanvas = Color(0xFF0B1320)
    val DarkCard = Color(0xFF101B2B)
    val DarkBorder = Color(0xFF26354D)
    val DarkInput = Color(0xFF162338)
    val DarkText = Color(0xFFF4F1E9)
    val DarkMuted = Color(0xFFA8B2C1)
}

data class SoftwareMePalette(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val inputBg: Color,
    val border: Color,
    val strongBorder: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDark: Color,
    val topBarBg: Color,
    val topBarText: Color,
    val primaryBtnBg: Color,
    val primaryBtnText: Color,
    val secondaryBtnBg: Color,
    val secondaryBtnText: Color,
    val disabledBtnBg: Color,
    val disabledBtnText: Color,
    val success: Color,
    val error: Color,
    val warning: Color
)

val LocalSoftwareMePalette = staticCompositionLocalOf {
    SoftwareMePalette(
        isDark = false,
        canvas = BrandColors.Ivory,
        card = BrandColors.CardWhite,
        inputBg = BrandColors.IvoryLight,
        border = BrandColors.SilverBorder,
        strongBorder = BrandColors.StrongBorder,
        textPrimary = BrandColors.DeepNavy,
        textMuted = BrandColors.MutedLight,
        accent = BrandColors.ChampagneGold,
        accentDark = BrandColors.GoldDark,
        topBarBg = BrandColors.DeepNavy,
        topBarText = BrandColors.Ivory,
        primaryBtnBg = BrandColors.DeepNavy,
        primaryBtnText = BrandColors.Ivory,
        secondaryBtnBg = BrandColors.IvoryLight,
        secondaryBtnText = BrandColors.DeepNavy,
        disabledBtnBg = BrandColors.SilverBorder,
        disabledBtnText = BrandColors.MutedLight,
        success = BrandColors.Success,
        error = BrandColors.Error,
        warning = BrandColors.Warning
    )
}

private fun loadBundledFontFamily(context: Context, choice: AppFontChoice): FontFamily {
    return when (choice) {
        AppFontChoice.GOHAR -> runCatching {
            FontFamily(
                Font("fonts/Gohar-Light.ttf", context.assets, FontWeight.Light),
                Font("fonts/Gohar-Medium.ttf", context.assets, FontWeight.Normal),
                Font("fonts/Gohar-Medium.ttf", context.assets, FontWeight.Medium),
                Font("fonts/Gohar-Bold.ttf", context.assets, FontWeight.Bold),
                Font("fonts/Gohar-Black.ttf", context.assets, FontWeight.Black)
            )
        }.getOrDefault(FontFamily.SansSerif)

        AppFontChoice.IRAN_NASTALIQ -> runCatching {
            FontFamily(
                Font("fonts/IranNastaliq.ttf", context.assets, FontWeight.Normal)
            )
        }.getOrDefault(FontFamily.Serif)

        AppFontChoice.CLASSIC_SERIF -> FontFamily.Serif
    }
}

@Composable
fun SoftwareMeTheme(
    isDark: Boolean,
    fontChoice: AppFontChoice,
    baseTextSizeSp: Float,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val fontFamily = remember(fontChoice) { loadBundledFontFamily(context, fontChoice) }

    val palette = remember(isDark) {
        if (isDark) {
            SoftwareMePalette(
                isDark = true,
                canvas = BrandColors.DarkCanvas,
                card = BrandColors.DarkCard,
                inputBg = BrandColors.DarkInput,
                border = BrandColors.DarkBorder,
                strongBorder = BrandColors.GoldDark,
                textPrimary = BrandColors.DarkText,
                textMuted = BrandColors.DarkMuted,
                accent = BrandColors.ChampagneGold,
                accentDark = BrandColors.GoldDark,
                topBarBg = BrandColors.DarkCard,
                topBarText = BrandColors.DarkText,
                primaryBtnBg = BrandColors.ChampagneGold,
                primaryBtnText = BrandColors.DeepNavy,
                secondaryBtnBg = BrandColors.DarkInput,
                secondaryBtnText = BrandColors.DarkText,
                disabledBtnBg = BrandColors.DarkBorder,
                disabledBtnText = BrandColors.DarkMuted,
                success = Color(0xFF4ADE80),
                error = Color(0xFFF87171),
                warning = Color(0xFFFBBF24)
            )
        } else {
            SoftwareMePalette(
                isDark = false,
                canvas = BrandColors.Ivory,
                card = BrandColors.CardWhite,
                inputBg = BrandColors.IvoryLight,
                border = BrandColors.SilverBorder,
                strongBorder = BrandColors.StrongBorder,
                textPrimary = BrandColors.DeepNavy,
                textMuted = BrandColors.MutedLight,
                accent = BrandColors.ChampagneGold,
                accentDark = BrandColors.GoldDark,
                topBarBg = BrandColors.DeepNavy,
                topBarText = BrandColors.Ivory,
                primaryBtnBg = BrandColors.DeepNavy,
                primaryBtnText = BrandColors.Ivory,
                secondaryBtnBg = BrandColors.IvoryLight,
                secondaryBtnText = BrandColors.DeepNavy,
                disabledBtnBg = BrandColors.SilverBorder,
                disabledBtnText = BrandColors.MutedLight,
                success = BrandColors.Success,
                error = BrandColors.Error,
                warning = BrandColors.Warning
            )
        }
    }

    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = BrandColors.ChampagneGold,
            onPrimary = BrandColors.DeepNavy,
            background = BrandColors.DarkCanvas,
            onBackground = BrandColors.DarkText,
            surface = BrandColors.DarkCard,
            onSurface = BrandColors.DarkText,
            outline = BrandColors.DarkBorder,
            error = Color(0xFFF87171)
        )
    } else {
        lightColorScheme(
            primary = BrandColors.DeepNavy,
            onPrimary = BrandColors.Ivory,
            background = BrandColors.Ivory,
            onBackground = BrandColors.DeepNavy,
            surface = BrandColors.CardWhite,
            onSurface = BrandColors.DeepNavy,
            outline = BrandColors.SilverBorder,
            error = BrandColors.Error
        )
    }

    val typography = remember(fontFamily, baseTextSizeSp) {
        Typography(
            titleLarge = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (baseTextSizeSp + 4f).sp
            ),
            titleMedium = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (baseTextSizeSp + 2f).sp
            ),
            bodyLarge = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = baseTextSizeSp.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = (baseTextSizeSp - 1f).coerceAtLeast(11f).sp
            ),
            labelMedium = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = (baseTextSizeSp - 2f).coerceAtLeast(10f).sp
            )
        )
    }

    CompositionLocalProvider(LocalSoftwareMePalette provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = typography,
            content = content
        )
    }
}
