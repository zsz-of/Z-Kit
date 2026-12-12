package com.zsz.zkit

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.NonNull
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File

class MainActivity : FlutterActivity() {
    private val channel = "com.zsz.zkit/installer"

    override fun configureFlutterEngine(@NonNull flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, channel)
            .setMethodCallHandler { call, result -> handle(call, result) }
    }

    private fun handle(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "cacheDir" -> result.success(cacheDir.absolutePath)

            "needsInstallPermission" -> result.success(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !packageManager.canRequestPackageInstalls()
            )

            "installPermissionIntent" -> {
                val intent = Intent(
                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                result.success(null)
            }

            "installApk" -> {
                val path = call.argument<String>("path")
                if (path.isNullOrEmpty()) {
                    result.error("NO_PATH", "APK path is empty", null)
                    return
                }
                val apk = File(path)
                if (!apk.exists()) {
                    result.error("NO_FILE", "APK file missing", null)
                    return
                }
                try {
                    val uri: Uri = FileProvider.getUriForFile(
                        this, "$packageName.fileprovider", apk
                    )
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val installers = packageManager.queryIntentActivities(intent, 0)
                    for (ri in installers) {
                        try {
                            grantUriPermission(
                                ri.activityInfo.packageName, uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (e: Exception) {
                            android.util.Log.w("ZKitInstaller", "grantUriPermission failed", e)
                        }
                    }
                    startActivity(intent)
                    result.success(null)
                } catch (e: Exception) {
                    android.util.Log.e("ZKitInstaller", "installApk failed", e)
                    result.error("INSTALL_FAILED", e.message, null)
                }
            }

            else -> result.notImplemented()
        }
    }
}
