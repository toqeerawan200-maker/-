package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.settings.FontStyleOption

val UrduNastaliqFontFamily = FontFamily(
    Font(R.font.noto_nastaliq_urdu, FontWeight.Normal)
)

val ArabicUthmanicFontFamily = FontFamily(
    Font(R.font.amiri, FontWeight.Normal)
)

val UrduNaskhFontFamily = FontFamily(
    Font(R.font.noto_naskh_arabic, FontWeight.Normal)
)

fun fontFamilyForOption(option: FontStyleOption): FontFamily = when (option) {
    FontStyleOption.NASKH -> UrduNaskhFontFamily
    FontStyleOption.NASTALIQ -> UrduNastaliqFontFamily
    FontStyleOption.AMIRI -> ArabicUthmanicFontFamily
}

fun buildAppTypography(
    fontStyle: FontStyleOption = FontStyleOption.NASKH,
    baseBodyFontSizeSp: Float = 16f
): Typography {
    val bodyFamily = fontFamilyForOption(fontStyle)
    val scale = (baseBodyFontSizeSp / 16f).coerceIn(0.8f, 1.75f)
    val lineMultiplier = if (fontStyle == FontStyleOption.NASTALIQ) 1.9f else 1.65f

    return Typography(
        displaySmall = TextStyle(
            fontFamily = UrduNastaliqFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (24f * scale).sp,
            lineHeight = (44f * scale).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (20f * scale).sp,
            lineHeight = (20f * scale * lineMultiplier).sp
        ),
        titleLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (18f * scale).sp,
            lineHeight = (18f * scale * lineMultiplier).sp
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16f * scale).sp,
            lineHeight = (16f * scale * lineMultiplier).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = baseBodyFontSizeSp.sp,
            lineHeight = (baseBodyFontSizeSp * lineMultiplier).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (14f * scale).sp,
            lineHeight = (14f * scale * lineMultiplier).sp
        ),
        labelLarge = TextStyle(
            fontFamily = UrduNaskhFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 20.sp
        ),
        labelMedium = TextStyle(
            fontFamily = UrduNaskhFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    )
}

val AppTypography = buildAppTypography()
