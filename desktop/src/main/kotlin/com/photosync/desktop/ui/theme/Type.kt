package com.photosync.desktop.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.photosync.shared.design.PhotoSyncTypographyTokens

val PhotoSyncFontFamily = FontFamily.SansSerif

val PhotoSyncTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = PhotoSyncTypographyTokens.TITLE_SP.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PhotoSyncTypographyTokens.SECTION_SP.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = PhotoSyncTypographyTokens.BODY_SP.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = PhotoSyncTypographyTokens.CAPTION_SP.sp,
        lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp,
    ),
)
