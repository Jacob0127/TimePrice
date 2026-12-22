package com.timeprice.app

import android.app.Application
import com.timeprice.app.data.AppRepository

class TimePriceApplication : Application() {
    lateinit var repository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = AppRepository(this)
    }
}
