package com.shilapi.xcertplay.aa

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * A bare navigation template: the surface fills the display and the host adds only the
 * action strip (Exit) and the pan button, which turns on drag delivery.
 */
class AaTestScreen(carContext: CarContext) : Screen(carContext) {
    private val renderer = AaSurfaceRenderer()

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                renderer.release()
            }
        })
    }

    override fun onGetTemplate(): Template =
        NavigationTemplate.Builder()
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setTitle(carContext.getString(R.string.aa_exit))
                            .setOnClickListener { carContext.finishCarApp() }
                            .build(),
                    )
                    .build(),
            )
            .setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build())
            .build()
}
