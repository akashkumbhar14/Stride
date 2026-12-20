package dev.stride.routine

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import kotlinx.coroutines.flow.MutableStateFlow

// Never write the global notification policy or turn off a user's existing rule.
class FocusRule(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val uri = Uri.parse("condition://${context.packageName}/study")
    private val prefs = context.getSharedPreferences("focus_rule", Context.MODE_PRIVATE)
    private val access get() = manager.isNotificationPolicyAccessGranted
    private fun condition(on: Boolean) = Condition(uri, "Stride study session",
        if (on) Condition.STATE_TRUE else Condition.STATE_FALSE)

    @Suppress("DEPRECATION")
    fun enable() {
        if (!access) {
            status.value = "Do Not Disturb access unavailable. Timer running without calls-only mode."
            return
        }
        try {
            val id = prefs.getString("id", null)?.takeIf {
                manager.getAutomaticZenRule(it)?.conditionId == uri
            } ?: run {
                val policy = ZenPolicy.Builder().disallowAllSounds()
                    .allowCalls(ZenPolicy.PEOPLE_TYPE_ANYONE).build()
                val rule = AutomaticZenRule("Stride focus", null,
                    ComponentName(context, MainActivity::class.java), uri, policy,
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY, true)
                val created = requireNotNull(manager.addAutomaticZenRule(rule))
                prefs.edit().putString("id", created).commit()
                created
            }
            manager.setAutomaticZenRuleState(id, condition(true))
            status.value = "Calls-only rule requested. Other Android modes can still restrict calls."
        } catch (_: RuntimeException) {
            release()
            status.value = "Android could not enable calls-only mode. Check system settings."
        }
    }

    fun release() {
        status.value = ""
        val id = prefs.getString("id", null) ?: return
        try {
            check(access)
            if (manager.getAutomaticZenRule(id)?.conditionId == uri) {
                manager.setAutomaticZenRuleState(id, condition(false))
                check(manager.removeAutomaticZenRule(id))
            }
            prefs.edit().remove("id").commit()
        } catch (_: RuntimeException) {
            status.value = "Check Android Do Not Disturb settings. Stride could not confirm rule removal."
        }
    }

    companion object { val status = MutableStateFlow("") }
}
