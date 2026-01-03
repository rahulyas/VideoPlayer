package com.rahul.videoplayer.video.pip

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.util.Rational
import androidx.media3.ui.PlayerView
import com.rahul.videoplayer.video.util.findActivity

/**
 * Enables PIP mode for the current activity with safe error handling.
 *
 * @param context Activity context.
 * @param defaultPlayerView Current video player controller.
 * @return true if PiP was successfully entered, false otherwise
 */
@Suppress("DEPRECATION")
internal fun enterPIPMode(context: Context, defaultPlayerView: PlayerView): Boolean {

    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
        Log.w("PiP", "Picture-in-Picture not supported on this device")
        return false
    }

    return try {
        val activity = context.findActivity()

        // Check if activity is in valid state for PiP
        if (!isActivityInValidStateForPip(activity)) {
            Log.w("PiP", "Activity not in valid state for PiP (must be resumed)")
            return false
        }

        // Disable controller before entering PiP
        defaultPlayerView.useController = false

        val success = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                params
                    .setTitle("Video Player")
                    .setAspectRatio(Rational(16, 9))
                    .setSeamlessResizeEnabled(true)
            } else
                params.setAspectRatio(Rational(16, 9))

            activity.enterPictureInPictureMode(params.build())
        } else {
            activity.enterPictureInPictureMode()
        }

        if (success == true) {
            Log.d("PiP", "Successfully entered Picture-in-Picture mode")
        } else {
            Log.w("PiP", "Failed to enter Picture-in-Picture mode")
        }

        success
    } catch (e: IllegalStateException) {
        Log.e("PiP", "IllegalStateException entering PiP: ${e.message}", e)
        // Re-enable controller if PiP failed
        defaultPlayerView.useController = true
        false
    } catch (e: Exception) {
        Log.e("PiP", "Unexpected error entering PiP: ${e.message}", e)
        // Re-enable controller if PiP failed
        defaultPlayerView.useController = true
        false
    } as Boolean
}

/**
 * Check if activity is in a valid state to enter PiP mode.
 * Activity must be resumed and not finishing.
 */
private fun isActivityInValidStateForPip(activity: Activity): Boolean {

    return try {
        // Check if activity is finishing
        if (activity.isFinishing) {
            return false
        }

        // Check if activity is destroyed
        if (activity.isDestroyed) {
            return false
        }

        // Additional check: activity should not already be in PiP mode
        if (activity.isInPictureInPictureMode) {
            return false
        }

        true
    } catch (e: Exception) {
        Log.e("PiP", "Error checking activity state: ${e.message}", e)
        false
    }
}

/**
 * Check that the current activity is in PIP mode.
 *
 * @return `true` if the activity is in pip mode.
 * (PIP mode is not supported in versions below Android N, so `false` is returned unconditionally.)
 */
internal fun Context.isActivityStatePipMode(): Boolean {

    return try {
        val currentActivity = findActivity()
        currentActivity.isInPictureInPictureMode
    } catch (e: Exception) {
        Log.e("PiP", "Error checking PiP state: ${e.message}", e)
        false
    }
}