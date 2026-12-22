package ma.bendi.music

import android.app.Application
import ma.bendi.music.data.Repo

class BendiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
    }
}
