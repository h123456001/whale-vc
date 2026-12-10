package com.rvc.app.hotkey

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-local UI status for the opt-in Root input service. */
object RootInputStatus {
    private val _detail = MutableStateFlow("默认关闭 · 读物理输入键码，不读取屏幕")
    val detail = _detail.asStateFlow()
    fun publish(value: String) { _detail.value = value }
}
