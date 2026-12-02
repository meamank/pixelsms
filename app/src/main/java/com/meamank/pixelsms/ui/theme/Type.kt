@file:OptIn(ExperimentalTextApi::class)

package com.meamank.pixelsms.ui.theme

import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.meamank.pixelsms.R

val PixelFontFamily: FontFamily =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        FontFamily(
            ((100..900) step 100).map { weight ->
                Font(
                    resId = R.font.roboto_flex_variable,
                    weight = FontWeight(weight),
                    variationSettings = FontVariation.Settings(
                        FontVariation.weight(weight),
                    ),
                )
            },
        )
    } else {
        FontFamily.SansSerif
    }

private fun pixelText(
    size: Int,
    height: Int,
    weight: FontWeight = FontWeight.Normal,
    spacing: Float = 0f,
) = TextStyle(
    fontFamily = PixelFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = height.sp,
    letterSpacing = spacing.sp,
)

val PixelTypography = Typography(
    displayLarge = pixelText(size = 57, height = 64, weight = FontWeight.Bold, spacing = -0.25f),
    displayMedium = pixelText(size = 45, height = 52, weight = FontWeight.Bold, spacing = 0f),
    displaySmall = pixelText(size = 36, height = 44, weight = FontWeight.Bold, spacing = 0f),

    headlineLarge = pixelText(size = 32, height = 40, weight = FontWeight.Bold, spacing = 0f),
    headlineMedium = pixelText(size = 28, height = 36, weight = FontWeight.SemiBold, spacing = 0f),
    headlineSmall = pixelText(size = 24, height = 32, weight = FontWeight.SemiBold, spacing = 0f),

    titleLarge = pixelText(size = 22, height = 28, weight = FontWeight.SemiBold, spacing = 0f),
    titleMedium = pixelText(size = 16, height = 24, weight = FontWeight.SemiBold, spacing = 0.15f),
    titleSmall = pixelText(size = 14, height = 20, weight = FontWeight.SemiBold, spacing = 0.1f),

    bodyLarge = pixelText(size = 16, height = 24, weight = FontWeight.Normal, spacing = 0.5f),
    bodyMedium = pixelText(size = 14, height = 20, weight = FontWeight.Normal, spacing = 0.25f),
    bodySmall = pixelText(size = 12, height = 16, weight = FontWeight.Normal, spacing = 0.4f),

    labelLarge = pixelText(size = 14, height = 20, weight = FontWeight.Medium, spacing = 0.1f),
    labelMedium = pixelText(size = 12, height = 16, weight = FontWeight.Medium, spacing = 0.5f),
    labelSmall = pixelText(size = 11, height = 16, weight = FontWeight.Medium, spacing = 0.5f),
)

