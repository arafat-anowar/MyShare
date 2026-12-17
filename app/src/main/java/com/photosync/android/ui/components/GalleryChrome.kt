package com.photosync.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photosync.android.ui.navigation.PhotoSyncDestination
import com.photosync.android.ui.theme.LocalGalleryChromeColors

/**
 * Floating translucent capsule navigation bar matching the One UI Gallery reference.
 */
@Composable
fun FloatingGalleryBottomBar(
    currentRoute: String?,
    isMenuOpen: Boolean,
    onSelectDestination: (PhotoSyncDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalGalleryChromeColors.current
    val destinations = PhotoSyncDestination.entries
    val selectedIndex = remember(currentRoute, isMenuOpen) {
        if (isMenuOpen) {
            destinations.indexOf(PhotoSyncDestination.Menu).coerceAtLeast(0)
        } else {
            destinations.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
        }
    }
    val pillProgress = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "NavBarPillSlide",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 36.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = chrome.pillBackground,
            border = BorderStroke(1.dp, chrome.pillBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .widthIn(max = 316.dp)
                .fillMaxWidth()
                .height(54.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 4.dp),
            ) {
                // GPU draw-phase sliding capsule indicator across tabs.
                Box(
                    modifier = Modifier
                        .fillMaxWidth(1f / destinations.size.toFloat())
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = pillProgress.value * size.width
                        }
                        .background(chrome.pillIndicator, RoundedCornerShape(24.dp)),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    destinations.forEach { destination ->
                        val selected = if (destination == PhotoSyncDestination.Menu) {
                            isMenuOpen
                        } else {
                            !isMenuOpen && currentRoute == destination.route
                        }
                        val tint by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(160, easing = FastOutSlowInEasing),
                            label = "NavTabTint",
                        )
                        val iconScale = animateFloatAsState(
                            targetValue = if (selected) 1.08f else 1f,
                            animationSpec = spring(
                                dampingRatio = 0.75f,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "NavIconScale",
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelectDestination(destination) },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = if (selected) destination.selectedIcon else destination.icon,
                                contentDescription = destination.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        val s = iconScale.value
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = destination.label,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Translucent 4x2 circular-icon popup panel shown when tapping Menu in the floating bar.
 * Contains strictly the 8 gallery Menu shortcuts; sync & management options live in Settings.
 */
@Composable
fun GalleryMenuOverlay(
    visible: Boolean,
    trashCount: Int = 0,
    onDismiss: () -> Unit,
    onVideosClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onRecentClick: () -> Unit,
    onShotTypesClick: () -> Unit,
    onPrivateAlbumClick: () -> Unit,
    onTrashClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onStudioClick: () -> Unit,
) {
    val chrome = LocalGalleryChromeColors.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(140, easing = FastOutSlowInEasing)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = chrome.menuBackground,
                border = BorderStroke(1.dp, chrome.pillBorder),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .animateEnterExit(
                        enter = scaleIn(
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            initialScale = 0.94f,
                        ),
                        exit = scaleOut(
                            animationSpec = tween(140, easing = FastOutSlowInEasing),
                            targetScale = 0.94f,
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                    .widthIn(max = 390.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        MenuCircleAction(
                            icon = Icons.Outlined.PlayCircleOutline,
                            label = "Videos",
                            onClick = {
                                onDismiss()
                                onVideosClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MenuCircleAction(
                            icon = Icons.Outlined.FavoriteBorder,
                            label = "Favorites",
                            onClick = {
                                onDismiss()
                                onFavoritesClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MenuCircleAction(
                            icon = Icons.Outlined.Schedule,
                            label = "Recent",
                            onClick = {
                                onDismiss()
                                onRecentClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MenuCircleAction(
                            icon = Icons.Outlined.PhotoCamera,
                            label = "Shot types",
                            onClick = {
                                onDismiss()
                                onShotTypesClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        MenuCircleAction(
                            icon = Icons.Outlined.Lock,
                            label = "Private\nalbum",
                            onClick = {
                                onDismiss()
                                onPrivateAlbumClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MenuCircleAction(
                            icon = Icons.Outlined.Delete,
                            label = if (trashCount > 0) "Trash ($trashCount)" else "Trash",
                            onClick = {
                                onDismiss()
                                onTrashClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MenuCircleAction(
                            icon = Icons.Outlined.Settings,
                            label = "Settings",
                            onClick = {
                                onDismiss()
                                onSettingsClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MenuCircleAction(
                            icon = Icons.Outlined.VideoLibrary,
                            label = "Studio",
                            onClick = {
                                onDismiss()
                                onStudioClick()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuCircleAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.background,
            shadowElevation = 2.dp,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Text(
            text = label,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
