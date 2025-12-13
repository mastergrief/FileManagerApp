package com.filemanager

import android.app.Application
import com.filemanager.data.database.AppDatabase

class FileManagerApp : Application() {

    val database: AppDatabase by lazy {
        AppDatabase.getDatabase(this)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: FileManagerApp
            private set
    }
}
