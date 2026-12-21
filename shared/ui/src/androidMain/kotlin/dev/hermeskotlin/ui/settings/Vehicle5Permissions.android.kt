package dev.hermeskotlin.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/** Android Auto's car data permissions for the Car data tool (androidApp handsfree5/Vehicle5Car.kt). */
private val VEHICLE5_PERMISSIONS = listOf(
    "com.google.android.gms.permission.CAR_SPEED",
    "com.google.android.gms.permission.CAR_FUEL",
    "com.google.android.gms.permission.CAR_MILEAGE",
)

/**
 * The car data permissions the Car data tool still lacks, asked when the user turns it on (Tools3Permissions.android.kt
 * calls this with one line). Only those this build declares: `foss`, with no Android Auto, declares none and asks nothing.
 */
internal fun vehicle5Missing(context: Context): Array<String> {
    val declared = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet()
    }.getOrNull().orEmpty()
    return VEHICLE5_PERMISSIONS.filter { it in declared && ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        .toTypedArray()
}
