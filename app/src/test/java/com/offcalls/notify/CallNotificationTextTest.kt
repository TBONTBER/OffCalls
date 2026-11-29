package com.offcalls.notify

import com.offcalls.data.Caller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Spec for [CallNotificationText] — the heads-up wording (PRD §5.3 / §5.2.4). */
class CallNotificationTextTest {

    private val zhang = Caller("张三", listOf("技术中台/后端组", "党委办公室"))
    private val li = Caller("李四", listOf("技术中台/后端组"))
    private val wang = Caller("王五", listOf("综合办"))
    private val zhao = Caller("赵六", listOf("综合办/档案室"))
    private val sun = Caller("孙七", listOf("后勤处"))
    private val qian = Caller("钱一", emptyList())

    @Test
    fun `one caller — title is the name, no prefix`() {
        assertEquals("李四", CallNotificationText.title(listOf(li)))
        assertEquals("技术中台/后端组", CallNotificationText.body(listOf(li)))
        assertNull(CallNotificationText.bigText(listOf(li)))
    }

    @Test
    fun `one caller with several organizations — joined, expanded one per line`() {
        assertEquals("张三", CallNotificationText.title(listOf(zhang)))
        assertEquals("技术中台/后端组；党委办公室", CallNotificationText.body(listOf(zhang)))
        assertEquals("技术中台/后端组\n党委办公室", CallNotificationText.bigText(listOf(zhang)))
    }

    @Test
    fun `one caller without organization — empty body`() {
        assertEquals("钱一", CallNotificationText.title(listOf(qian)))
        assertEquals("", CallNotificationText.body(listOf(qian)))
        assertNull(CallNotificationText.bigText(listOf(qian)))
    }

    @Test
    fun `two callers — 甲 或 乙`() {
        val two = listOf(wang, zhao)
        assertEquals("王五 或 赵六", CallNotificationText.title(two))
        assertEquals("综合办；综合办/档案室", CallNotificationText.body(two))
        assertEquals("王五 · 综合办\n赵六 · 综合办/档案室", CallNotificationText.bigText(two))
    }

    @Test
    fun `three or more callers — first two plus count`() {
        val many = listOf(wang, zhao, sun, zhang, qian)
        assertEquals("王五、赵六 等 5 人", CallNotificationText.title(many))
        assertEquals("综合办；综合办/档案室；后勤处；技术中台/后端组；党委办公室", CallNotificationText.body(many))
        assertEquals(
            "王五 · 综合办\n赵六 · 综合办/档案室\n孙七 · 后勤处\n张三 · 技术中台/后端组；党委办公室\n钱一",
            CallNotificationText.bigText(many),
        )
    }

    @Test
    fun `body drops an organization repeated across callers`() {
        val two = listOf(wang, Caller("周八", listOf("综合办")))
        assertEquals("综合办", CallNotificationText.body(two))
    }
}
