package com.meshsetu.app

import android.app.Application

class MeshSetuApp : Application() {
    lateinit var nearbyManager: NearbyManager
        private set

    override fun onCreate() {
        super.onCreate()
        nearbyManager = NearbyManager(this)
    }
}
