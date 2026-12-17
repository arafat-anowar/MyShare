package com.photosync.desktop.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.photosync.shared.design.PhotoSyncTypographyTokens

val PhotoSyncFontFamily = FontFamily.SansSerif

val PhotoSyncTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = PhotoSyncTypographyTokens.TITLE_SP.sp,
        lineHeight = 32.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PhotoSyncFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PhotoSyncTypographyTokens.SECTION_SP.sp,
        lineHeight = 24.sp,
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
)
