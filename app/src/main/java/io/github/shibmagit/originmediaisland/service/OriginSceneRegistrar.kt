package io.github.shibmagit.originmediaisland.service

import android.app.NotificationManager
import android.content.Context
import android.util.Log

/**
 * Best-effort runtime check for OriginOS's internal scene allow-list hook.
 * Safely catches and reports status on builds where the hidden method is absent or restricted.
 */
object OriginSceneRegistrar {

    private const val TAG = "OriginSceneRegistrar"

    private val KNOWN_SCENES = listOf(
        "NAVIGATION", "MOVIE", "HEALTH_REGISTER", "TAXI", "TAKEOUT", "DELIEVERY",
        "CAR_STATE", "METTING", "TRAIN", "FLIGHT", "INCALLING", "VOIPCALL",
        "TIMER", "RIDE_GUIDE", "CRITICAL"
    )

    fun registerBestEffort(context: Context): String {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return "NotificationManager unavailable"

        return try {
            val method = NotificationManager::class.java.getMethod(
                "setSuperXInfosSceneList",
                List::class.java,
                List::class.java,
                List::class.java,
                List::class.java
            )
            val scenes = ArrayList(KNOWN_SCENES)
            val flags = ArrayList<String>(scenes.size)
            val pkgs = ArrayList<String>(scenes.size)
            val enabled = ArrayList<String>(scenes.size)
            repeat(scenes.size) {
                flags.add("true")
                pkgs.add(context.packageName)
                enabled.add("true")
            }
            method.invoke(nm, scenes, flags, pkgs, enabled)
            "Registered (${context.packageName})"
        } catch (nsm: NoSuchMethodException) {
            "Not exposed on this ROM"
        } catch (t: Throwable) {
            Log.w(TAG, "Scene registration skipped", t)
            "Skipped: ${t.javaClass.simpleName}"
        }
    }
}
