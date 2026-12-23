package com.friescraft.spatial.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.friescraft.spatial.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
