package studio.mote.life.ui.habitat.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.OpenStageResult
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.*
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import studio.mote.life.domain.model.Reef
import studio.mote.life.ui.habitat.*

@Composable
private fun Action(label: String, click: () -> Unit) {
    Button(onClick = click, size = ButtonDefaults.Max, modifier = Modifier.size(158.dp, 68.dp),
        colors = ButtonDefaults.buttonColors(containerColor = PicoTheme.colorScheme.fillPrimary,
            contentColor = PicoTheme.colorScheme.labelPrimary)) {
        Text(text = label, color = PicoTheme.colorScheme.labelPrimary, style = PicoTheme.typography.titleLarge)
    }
}

@Composable
fun Controls(state: HabitatUiState, onEvent: (HabitatEvent) -> Unit, open: () -> Unit) {
    val nav = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    Row(Modifier.size(980.dp, 108.dp).clip(RoundedCornerShape(54.dp))
        .backgroundMaterial(true, Material.Thick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        Action("投喂左礁") { onEvent(HabitatEvent.Feed(Reef.LEFT)) }
        Text(text = if (error) "未能切换" else state.status, color = PicoTheme.colorScheme.fillPrimary,
            style = PicoTheme.typography.titleLarge)
        Action("投喂右礁") { onEvent(HabitatEvent.Feed(Reef.RIGHT)) }
        Action(if (Room.open) "退出感应" else "动作感应") {
            if (!busy) scope.launch {
                busy = true
                error = false
                try {
                    if (Room.open) nav.closeStage()
                    else error = nav.openStage(ROOM, style = StageStyle.Mixed) != OpenStageResult.Allowed
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = true
                } finally {
                    busy = false
                }
            }
        }
        Action("观察手记", open)
    }
}

@Composable
fun Journal(state: HabitatUiState) {
    val m = state.memory
    val colors = PicoTheme.colorScheme
    val type = PicoTheme.typography
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(text = "观察手记", color = colors.labelPrimary, style = type.headlineSmall)
            val age = if (state.age >= 1440) "相遇 ${state.age / 1440} 天" else "相遇 ${state.age} 分钟"
            Text(text = age, color = colors.labelSecondary, style = type.bodyLarge)
        }
        Text(text = m.note, color = colors.labelPrimary, style = type.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("左礁 ${m.left} 餐", "右礁 ${m.right} 餐", "回访 ${m.returns} 次").forEach {
                Text(text = it, color = colors.interaction, style = type.titleMedium)
            }
        }
        Text(text = if (Room.open) "面向小鳐，轻轻歪头，或在身前伸出手掌。快速凑近时它会躲开。" else state.tip, color = colors.labelPrimary, style = type.bodyLarge)
    }
}
