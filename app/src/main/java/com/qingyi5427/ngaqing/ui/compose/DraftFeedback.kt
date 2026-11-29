package com.qingyi5427.ngaqing.ui.compose

internal enum class DraftFeedback(val label: String) {
    Idle("内容会自动保存为草稿"),
    Loading("正在载入草稿…"),
    Restored("已恢复草稿"),
    Saving("正在保存草稿…"),
    Saved("草稿已保存"),
    SaveFailed("草稿保存失败"),
    RestoreFailed("草稿读取失败")
}
