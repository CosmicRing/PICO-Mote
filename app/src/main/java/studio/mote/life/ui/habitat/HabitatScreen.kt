package studio.mote.life.ui.habitat

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import studio.mote.life.data.repository.LocalMemoryRepository
import studio.mote.life.ui.habitat.components.Journal
import studio.mote.life.ui.habitat.components.Lagoon

const val JOURNAL = "MoteFieldNotes"

private object Windows : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    private var clients = 0
    fun join() { clients++ }
    fun leave() { if (--clients == 0) viewModelStore.clear() }
}

@Composable
fun HabitatScreen(journal: Boolean = false) {
    val context = LocalContext.current.applicationContext
    val factory = remember(context) {
        viewModelFactory {
            initializer {
                HabitatViewModel(LocalMemoryRepository(context.getSharedPreferences("mote1", Context.MODE_PRIVATE)))
            }
        }
    }
    val model: HabitatViewModel = viewModel(viewModelStoreOwner = Windows, factory = factory)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(model, owner) {
        Windows.join()
        val observer = LifecycleEventObserver { _, event ->
            if (!journal) when (event) {
                Lifecycle.Event.ON_START -> model.onEvent(HabitatEvent.Resume)
                Lifecycle.Event.ON_STOP -> model.onEvent(HabitatEvent.Pause)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (!journal) model.onEvent(HabitatEvent.Pause)
            Windows.leave()
        }
    }
    val nav = LocalSpatialNavigator.current
    if (journal) {
        val state by model.state.collectAsStateWithLifecycle()
        Journal(state) { model.onEvent(HabitatEvent.ForgetMotion) }
    } else {
        Lagoon(model) { nav.openWindowContainer(id = JOURNAL, tag = "notes") }
    }
}