package com.hephaestus.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.ui.theme.LocalCategoryColors

val FileCategory.icon: ImageVector
    get() = when (this) {
        FileCategory.VIDEO -> Icons.Outlined.Movie
        FileCategory.IMAGE -> Icons.Outlined.Image
        FileCategory.AUDIO -> Icons.Outlined.MusicNote
        FileCategory.DOCUMENT -> Icons.Outlined.Description
        FileCategory.ARCHIVE -> Icons.Outlined.FolderZip
        FileCategory.APK -> Icons.Outlined.Android
        FileCategory.OTHER -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }

/** Category icon on a tinted tile, so type is shown by shape as well as colour. */
@Composable
fun CategoryIcon(category: FileCategory, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val color = LocalCategoryColors.current[category]
    Box(
        modifier = modifier
            .size(size)
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon, contentDescription = category.label, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}
