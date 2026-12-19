package app.songline

import android.app.Application
import app.songline.core.AppContainer

class SonglineApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
