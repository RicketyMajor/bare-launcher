package dev.ricketymajor.bare

import android.app.Application

class BareApp : Application() {
    val container by lazy { AppContainer(this) }
}
