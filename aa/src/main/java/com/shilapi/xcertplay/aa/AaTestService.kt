package com.shilapi.xcertplay.aa

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/** Navigation-category car app: the only category that may draw on the car surface. */
class AaTestService : CarAppService() {
    // Sideloaded test build; Android Auto's "Unknown sources" setting gates who can reach it.
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = AaTestSession()
}

class AaTestSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = AaTestScreen(carContext)
}
