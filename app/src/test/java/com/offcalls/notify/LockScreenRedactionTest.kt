package com.offcalls.notify

import com.offcalls.data.Caller
import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec for [LockScreenRedaction] — 锁屏隐私模式 (PRD §5.3.2). */
class LockScreenRedactionTest {

    private fun title(vararg callers: Caller) = LockScreenRedaction.redactedTitle(callers.toList())

    @Test
    fun `shows only the first-level organization`() {
        assertEquals("示例科技", title(Caller("张三", listOf("示例科技 / 技术中台"))))
    }

    @Test
    fun `empty organization falls back to placeholder`() {
        assertEquals("号码簿联系人", title(Caller("张三", emptyList())))
        assertEquals("号码簿联系人", title(Caller("张三", listOf("   "))))
    }

    @Test
    fun `several organizations — distinct first levels, never a name or count`() {
        assertEquals(
            "技术中台、党委办公室",
            title(
                Caller("张三", listOf("技术中台/后端组", "党委办公室")),
                Caller("李四", listOf("技术中台/前端组")),
            ),
        )
    }

    @Test
    fun `organization is trimmed`() {
        assertEquals("示例科技", title(Caller("张三", listOf("  示例科技 "))))
    }
}
