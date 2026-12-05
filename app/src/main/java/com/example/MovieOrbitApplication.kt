package com.example

import android.app.Application
import com.example.security.DeviceCryptoVault

class MovieOrbitApplication : Application() {
  lateinit var cryptoVault: DeviceCryptoVault
    private set

  override fun onCreate() {
    super.onCreate()
    cryptoVault = DeviceCryptoVault(applicationContext)
  }
}
