package dev.cordless.loft

import android.app.Application
import android.content.Context

class LoftApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

val Context.loft: AppContainer get() = (applicationContext as LoftApp).container
