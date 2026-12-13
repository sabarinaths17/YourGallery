package dev.keepsake.gallery

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.keepsake.gallery.ui.App
import dev.keepsake.gallery.ui.GridOptions

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        GridOptions.load(applicationContext)
        val state = (application.let { lastState }) ?: AppState(applicationContext).also { lastState = it }
        setContent { App(state) }
    }

    override fun onResume() {
        super.onResume()
        lastState?.let { it.granted = hasAccess(); it.refresh() }
    }

    fun mediaPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT == 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasAccess(): Boolean = mediaPermissions().any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private companion object {
        var lastState: AppState? = null
    }
}
