package com.qingyi5427.ngaqing

import android.os.Bundle
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.qingyi5427.ngaqing.data.local.AppDatabase
import com.qingyi5427.ngaqing.ui.NgaNavHost
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var database: dagger.Lazy<AppDatabase>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Open the same Room singleton used by the destination while Compose
        // and navigation start up. No rows or account snapshots are prefetched.
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val db = database.get()
                if (!db.isOpen) db.openHelper.writableDatabase
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Let the normal DAO path handle an unsuccessful open.
            }
        }
        // Native/Coil requests use the account interceptors. Each WebView entry
        // synchronizes its own cookies before loading, without starting Chromium here.
        // 预测性返回 + 全面屏（edge-to-edge）：系统驱动滑动返回手势，NavHost 自动联动
        enableEdgeToEdge()
        requestMaxRefreshRate()
        setContent {
            NgaNavHost()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Keep the current navigation tree and WebView form while the window folds or rotates.
        // Compose observes the updated constraints and WindowInfoTracker reports the new fold.
        requestMaxRefreshRate()
    }

    /** 显式选用屏幕支持的最高刷新率（如 120Hz），否则部分机型会把第三方应用限制在 60Hz。 */
    private fun requestMaxRefreshRate() {
        val displayManager = getSystemService(DisplayManager::class.java) ?: return
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val currentMode = display.mode
        // 只在当前物理分辨率下选最高刷新率，避免某些设备为追求 Hz 意外切换分辨率。
        val modes = display.supportedModes.filter {
            it.physicalWidth == currentMode.physicalWidth &&
                it.physicalHeight == currentMode.physicalHeight
        }
        if (modes.isEmpty()) return
        val best = modes.maxByOrNull { it.refreshRate } ?: return
        val params = window.attributes
        if (params.preferredDisplayModeId == best.modeId) return
        params.preferredDisplayModeId = best.modeId
        window.attributes = params
    }
}
