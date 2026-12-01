package net.pixelsystems.sudotape2.ui.components

import androidx.compose.ui.graphics.vector.ImageVector

/** The open marker's style is the default for new markers. Material Icons' "Star", Copyright Google, Apache 2.0. */
val StarIcon: ImageVector = materialIcon(
    "Star",
    "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z",
)

/** Makes the open marker's style the default for new markers. Material Icons' "Star Border". */
val StarOutlineIcon: ImageVector = materialIcon(
    "StarBorder",
    "M22,9.24l-7.19,-0.62L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21 12,17.27 18.18,21l-1.63,-7.03L22,9.24z" +
        "M12,15.4l-3.76,2.27 1,-4.28 -3.32,-2.88 4.38,-0.38L12,6.1l1.71,4.04 4.38,0.38 -3.32,2.88 1,4.28L12,15.4z",
)
