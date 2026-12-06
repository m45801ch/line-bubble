package com.example.service

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import com.example.data.AppSource
import com.example.data.PendingIntentStore

sealed interface LaunchChatResult {
    data object OpenedDirectChat : LaunchChatResult
    data class OpenedAppHome(val source: AppSource) : LaunchChatResult
    data class AppNotInstalled(val source: AppSource) : LaunchChatResult
}

object ConversationLauncher {

    fun openConversation(
        context: Context,
        pendingIntentStore: PendingIntentStore,
        conversationKey: String,
        source: AppSource,
        preferredPackageName: String,
    ): LaunchChatResult {
        val capturedIntent = pendingIntentStore.get(conversationKey)
            ?: MessageNotificationListenerService.findActiveContentIntent(conversationKey)?.also {
                pendingIntentStore.put(conversationKey, it)
            }

        if (capturedIntent != null) {
            if (sendCapturedPendingIntent(context, capturedIntent)) {
                return LaunchChatResult.OpenedDirectChat
            }
            pendingIntentStore.remove(conversationKey)
        }

        return openSourceApp(
            context = context,
            source = source,
            preferredPackageName = preferredPackageName,
        )
    }

    private fun sendCapturedPendingIntent(
        context: Context,
        pendingIntent: PendingIntent,
    ): Boolean {
        val optionsBundle = buildBalAllowedOptionsBundle()
        try {
            if (optionsBundle != null) {
                pendingIntent.send(context, 0, null, null, null, null, optionsBundle)
            } else {
                pendingIntent.send()
            }
            return true
        } catch (_: PendingIntent.CanceledException) {
            return false
        } catch (_: SecurityException) {
            if (context is Activity) {
                return try {
                    context.startIntentSender(
                        pendingIntent.intentSender,
                        null,
                        0,
                        0,
                        0,
                        optionsBundle,
                    )
                    true
                } catch (_: IntentSender.SendIntentException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            return false
        } catch (_: Exception) {
            return false
        }
    }

    private fun buildBalAllowedOptionsBundle(): Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return ActivityOptions.makeBasic().apply {
            setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            )
        }.toBundle()
    }

    fun openSourceApp(
        context: Context,
        source: AppSource,
        preferredPackageName: String = source.primaryPackageName,
    ): LaunchChatResult {
        val pm = context.packageManager
        val candidates = (listOf(preferredPackageName) + source.supportedPackageNames)
            .filter { it.isNotBlank() }
            .distinct()

        for (pkg in candidates) {
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return LaunchChatResult.OpenedAppHome(source)
            }
            val mainQuery = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(pkg)
            }
            val resolved = pm.queryIntentActivities(mainQuery, 0).firstOrNull()?.activityInfo
            if (resolved != null) {
                val explicit = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setClassName(resolved.packageName, resolved.name)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(explicit)
                return LaunchChatResult.OpenedAppHome(source)
            }
        }
        return LaunchChatResult.AppNotInstalled(source)
    }

    fun isSourceInstalled(context: Context, source: AppSource): Boolean {
        val pm = context.packageManager
        return source.supportedPackageNames.any { pkg ->
            pm.getLaunchIntentForPackage(pkg) != null ||
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(pkg, 0)
                    }
                    true
                }.getOrDefault(false)
        }
    }
}
