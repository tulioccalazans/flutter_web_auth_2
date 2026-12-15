package com.linusu.flutter_web_auth_2

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log

open class CallbackActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d(LOG_TAG, "CallbackActivity.onCreate: intent=$intent, data=${intent?.data}")

        val url = intent?.data ?: fixAutoVerifyNotWorks(intent)
        val scheme = url?.scheme

        if (scheme != null) {
            val callback = FlutterWebAuth2Plugin.callbacks.remove(scheme)
            if (callback != null) {
                Log.i(LOG_TAG, "App is alive. Resolving callback for scheme: $scheme")
                callback.success(url.toString())
            } else {
                // APP IS DEAD: Forward to MainActivity via the system launcher intent
                Log.w(LOG_TAG, "App process is dead. Forwarding callback URI to launcher activity: $url")
                val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                if (launchIntent != null) {
                    val mainIntent = Intent(Intent.ACTION_VIEW, url)
                    mainIntent.component = launchIntent.component
                    // FLAG_ACTIVITY_CLEAR_TASK ensures that the zombie MainActivity is removed
                    // and a new instance receives the link in onCreate.
                    mainIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    startActivity(mainIntent)
                    finish()
                    return
                }
            }
        } else {
            Log.w(LOG_TAG, "CallbackActivity: No scheme found in URL: $url")
        }
        returnToAuthTask(AuthenticationManagementActivity.createResponseHandlingIntent(this))
        finish()
    }

    private fun returnToAuthTask(intent: Intent) {
        val authTaskId = AuthenticationManagementActivity.authTaskId
        if (authTaskId != -1 && authTaskId != taskId) {
            val authTask = getSystemService(ActivityManager::class.java)?.appTasks?.firstOrNull {
                it.taskId() == authTaskId
            }
            if (authTask != null) {
                authTask.startActivity(this, intent, null)
                return
            }
        }
        startActivity(intent)
    }

    private fun ActivityManager.AppTask.taskId(): Int? {
        // `getTaskInfo()` is annotated `@Nullable` from the Android 17 (API 37)
        // SDK on, so an app compiling against it cannot read it unchecked. A
        // task without info is never the auth task.
        val info: ActivityManager.RecentTaskInfo? = taskInfo
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info?.taskId
        } else {
            @Suppress("deprecation")
            info?.persistentId
        }
    }


    /** Fix sometimes android:autoVerify="true" cannot works when it can't access Google after installation.
     * See https://stackoverflow.com/questions/76383106/auto-verify-not-always-working-in-app-links-using-android
     *
     * must register in AndroidManifest.xml :
     * <intent-filter>
     *     <action android:name="android.intent.action.SEND" />
     *     <category android:name="android.intent.category.DEFAULT" />
     *     <data android:mimeType="text/plain" />
     *</intent-filter>
     */
    private fun fixAutoVerifyNotWorks(intent: Intent?): Uri? {
        if (intent?.action == Intent.ACTION_SEND && "text/plain" == intent.type) {
            return intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                try {
                    //scheme://host/path#id_token=xxx
                    return Uri.parse(it)
                } catch (e: Exception) {
                    return null
                }
            }
        }
        return null
    }

}
