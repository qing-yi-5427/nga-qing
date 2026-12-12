package com.qingyi5427.ngaqing.benchmark

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

internal const val TARGET_PACKAGE = "com.qingyi5427.ngaqing"

/**
 * 覆盖论坛最常见的热路径：启动、等待首屏、连续上下滚动。
 * 生成启动基线时允许没有列表。滚动基准必须找到列表，避免只记录启动。
 */
internal fun UiDevice.runForumJourney(requireList: Boolean = false, startActivity: () -> Unit) {
    wakeUp()
    startActivity()
    waitForIdle()
    val selector = By.pkg(TARGET_PACKAGE).scrollable(true)
    val scrollable = if (requireList) {
        checkNotNull(wait(Until.findObject(selector), 5_000)) {
            "未找到可滚动的论坛列表，请检查首屏数据或登录状态"
        }
    } else findObject(selector) ?: return
    val margin = scrollable.visibleBounds.width() / 8
    scrollable.setGestureMargin(margin)
    repeat(3) { scrollable.fling(Direction.DOWN) }
    repeat(2) { scrollable.fling(Direction.UP) }
    waitForIdle()
}
