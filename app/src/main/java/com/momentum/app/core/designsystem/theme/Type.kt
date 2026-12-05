package com.momentum.app.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal val MomentumTypography = Typography().let { defaults ->
    defaults.copy(
        headlineLarge = defaults.headlineLarge.copy(
            fontSize = 32.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.5).sp,
        ),
        titleLarge = defaults.titleLarge.copy(
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        titleMedium = defaults.titleMedium.copy(
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        ),
        bodyLarge = defaults.bodyLarge.copy(fontSize = 16.sp),
        bodyMedium = defaults.bodyMedium.copy(fontSize = 14.sp),
        labelLarge = defaults.labelLarge.copy(
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}
