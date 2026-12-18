package studio.mote.life.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import studio.mote.life.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
