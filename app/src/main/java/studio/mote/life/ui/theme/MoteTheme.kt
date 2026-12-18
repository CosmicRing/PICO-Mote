package studio.mote.life.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.ui.design.ColorScheme
import com.pico.spatial.ui.design.systemColorScheme

@Composable
fun moteColors(): ColorScheme {
    val system = systemColorScheme(LocalContext.current)
    return system.copy(
        fillPrimary = Color(0xFF123C54), // design-style: fixed-figma-color tidal ink
        fillSecondary = system.fillSecondary,
        fillTertiary = system.fillTertiary,
        fillLight = system.fillLight,
        labelPrimaryLight = system.labelPrimaryLight,
        labelPrimary = Color(0xFFF4FFFC), // design-style: fixed-figma-color pearl
        labelSecondary = Color(0xFFE1F4F2), // design-style: fixed-figma-color foam
        labelTertiary = system.labelTertiary,
        labelQuaternary = system.labelQuaternary,
        lightenHover = system.lightenHover,
        lightenPressed = system.lightenPressed,
        error = system.error,
        alert = system.alert,
        passable = system.passable,
        dividerLine = system.dividerLine,
        interaction = Color(0xFF8FEADB), // design-style: fixed-figma-color Mote
    )
}
