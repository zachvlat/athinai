package com.zachvlat.athinai

import android.app.Application
import com.zachvlat.athinai.data.LocationProvider
import com.zachvlat.athinai.data.OasaRepository
import org.osmdroid.config.Configuration

class AthinaiApp : Application() {

    val repository: OasaRepository by lazy { OasaRepository(this) }
    val locationProvider: LocationProvider by lazy { LocationProvider(this) }

    override fun onCreate() {
        super.onCreate()
        // osmdroid needs its configuration (user agent, tile cache location)
        // loaded before any MapView is created.
        Configuration.getInstance().load(
            this,
            getSharedPreferences("osmdroid", MODE_PRIVATE)
        )
        Configuration.getInstance().userAgentValue = "Athinaí/1.0 ($packageName)"
    }
}
