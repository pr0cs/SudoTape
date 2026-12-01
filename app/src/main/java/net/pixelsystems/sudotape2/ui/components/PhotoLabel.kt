package net.pixelsystems.sudotape2.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import net.pixelsystems.sudotape2.R
import net.pixelsystems.sudotape2.data.StoredPhoto

/** What a photo is called on screen: the name the user gave it, or "Photo 2" for the second until they do. */
@Composable
fun photoLabel(photo: StoredPhoto, index: Int): String =
    photo.name.ifBlank { stringResource(R.string.photo_number, index + 1) }
