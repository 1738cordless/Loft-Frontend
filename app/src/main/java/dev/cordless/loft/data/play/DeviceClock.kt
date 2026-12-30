package dev.cordless.loft.data.play

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.time.ZoneId

class DeviceClock(context: Context) : PlayClock {
    // It cannot change while Loft runs, so it is read once.
    private val boot by lazy {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, Moment.NO_BOOT_COUNT)
    }

    override fun now() = Moment(System.currentTimeMillis(), SystemClock.elapsedRealtime(), SystemClock.uptimeMillis(), boot)
    override fun zone(): ZoneId = ZoneId.systemDefault()
}
