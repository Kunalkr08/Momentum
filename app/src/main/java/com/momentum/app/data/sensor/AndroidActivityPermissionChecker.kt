package com.momentum.app.data.sensor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.momentum.app.domain.repository.ActivityPermissionChecker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidActivityPermissionChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ActivityPermissionChecker {
    override fun hasActivityRecognitionPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED
}
