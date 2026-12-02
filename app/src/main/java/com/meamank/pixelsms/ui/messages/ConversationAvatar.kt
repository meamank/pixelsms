package com.meamank.pixelsms.ui.messages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.meamank.pixelsms.R
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConversationAvatar(
    address: String,
    sender: String,
    photoUri: String? = null,
    modifier: Modifier = Modifier
){
    val polygon = remember(address) {
        val shapes = listOf(
            MaterialShapes.Circle,
            MaterialShapes.Cookie4Sided,
            MaterialShapes.Cookie7Sided,
            MaterialShapes.Clover4Leaf,
            MaterialShapes.Ghostish,
            MaterialShapes.Slanted
        )

        val shapeIndex = Math.floorMod(address.hashCode(), shapes.size)
        shapes[shapeIndex]
    }

    val initials = remember(sender, address) {
        val words = sender.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        when {
            words.isEmpty() -> address.firstOrNull()?.toString() ?: "?"
            words.size == 1 -> words.first().take(1)
            else -> "${words.first().first()}${words.last().first()}"
        }.uppercase(Locale.ROOT)
    }

    Surface(
        modifier = modifier.size(48.dp),
        shape = polygon.toShape(),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (photoUri != null) {
                SubcomposeAsyncImage(
                    model = photoUri,
                    contentDescription = stringResource(R.string.avatar_contact_photo),
                    // Center-crop so a non-square portrait fills the tile.
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    // Show the letter until the photo decodes, and keep it if
                    // the photo has since disappeared from the address book.
                    loading = { InitialsLabel(initials) },
                    error = { InitialsLabel(initials) },
                )
            } else {
                InitialsLabel(initials)
            }
        }
    }
}

@Composable
private fun InitialsLabel(initials: String) {
    Text(
        text = initials,
        maxLines = 1,
        style = MaterialTheme.typography.titleSmall
    )
}
