package com.momentum.app.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal val MomentumTypography = Typography().let { defaults ->
    defaults.copy(
        headlineLarge = defaults.headlineLarge.copy(
            fontSize = 32.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
        ),
        headlineMedium = defaults.headlineMedium.copy(
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
        ),
        titleLarge = defaults.titleLarge.copy(
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
        ),
        titleMedium = defaults.titleMedium.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        bodyLarge = defaults.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = defaults.bodyMedium.copy(fontSize = 14.sp, lineHeight = 18.sp),
        bodySmall = defaults.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = defaults.labelLarge.copy(
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        labelMedium = defaults.labelMedium.copy(fontSize = 12.sp, lineHeight = 15.sp),
        labelSmall = defaults.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
    )
}
