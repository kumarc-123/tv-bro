package com.phlox.tvwebbrowser.home

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.phlox.tvwebbrowser.R

/**
 * Anek Latin, one variable font with the axes of weight and width; other scripts come from the fonts of the system.
 * Android before 8 does not vary fonts: it shows the regular one.
 */
internal object HomeFonts {
    private const val NARROW = 78f
    private const val NORMAL = 100f
    private const val WIDE = 112f

    val Text = FontFamily(font(FontWeight.Normal, NORMAL), font(FontWeight.Medium, NORMAL), font(FontWeight.SemiBold, NORMAL))
    /** The numbers of the keys */
    val Narrow = FontFamily(font(FontWeight.Medium, NARROW))
    val Wide = FontFamily(font(FontWeight.Bold, WIDE))

    private fun font(weight: FontWeight, width: Float) = Font(R.font.anek_latin, weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.width(width)))
}
