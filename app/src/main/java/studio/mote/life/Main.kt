package studio.mote.life

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.*
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import studio.mote.life.ui.habitat.HabitatScreen
import studio.mote.life.ui.habitat.JOURNAL
import studio.mote.life.ui.theme.moteColors

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme(colorScheme = moteColors()) { HabitatScreen() }
        }
        WindowContainer(
            id = JOURNAL, form = Form.Planar,
            defaultSize = WindowContainerSize(width = 460.dp, height = 344.dp),
            resizeType = ContainerResizeType.ContentSize,
            placement = {
                containers.firstOrNull { it.id == "MoteHabitat" }
                    ?.let { Placement.right(it) } ?: Placement.none()
            }
        ) {
            PicoTheme(colorScheme = moteColors()) {
                Box(Modifier.windowConstraints(width = 460.dp, height = 344.dp)) {
                    HabitatScreen(journal = true)
                }
            }
        }
    }