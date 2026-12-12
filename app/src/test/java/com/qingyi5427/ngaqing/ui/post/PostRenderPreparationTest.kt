package com.qingyi5427.ngaqing.ui.post

import com.qingyi5427.ngaqing.data.model.Post
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PostRenderPreparationTest {
    private fun post(pid: Int, floor: Int, content: String, signature: String = "") =
        Post("99", pid.toString(), "作者$pid", "1", "标题", 1L, floor, content, signature)

    private fun header(pid: Int) =
        "Reply to [pid=$pid,99,1]Reply[/pid] Post by [uid=1][/uid] (2026-01-01)"

    @Test fun appendingUsesPointLookupsOnlyAndResolvesBothEarlierAndLaterFloors() = runBlocking {
        val first = prepareRenderData(listOf(post(100, 3, "原楼层")), emptyMap())
        val lookups = mutableListOf<String>()
        // Fail if parsing an appended page walks the accumulated thread to rebuild its index.
        val previous = object : AbstractMap<String, PostRenderData>() {
            override val entries: Set<Map.Entry<String, PostRenderData>>
                get() = error("Append must not scan older floors")

            override fun get(key: String): PostRenderData? {
                lookups.add(key)
                return first[key]
            }
        }
        val next = prepareRenderData(listOf(
            post(110, 10, header(100)),
            post(111, 11, header(112)),
            post(112, 12, "本页后面的楼层")
        ), emptyMap(), previous)
        assertEquals(listOf("100"), lookups)
        assertEquals(PostBlock.ReplyTo("作者100", 3), next.getValue("110").body.single())
        assertEquals(PostBlock.ReplyTo("作者112", 12), next.getValue("111").body.single())
    }

    @Test fun openingChunksPreserveVisibleBlocksAndSignaturesOnlyShareWithinOnePage() = runBlocking {
        val content = (1..81).joinToString("<br/>") { "段落$it" }
        val raw = PostContentParser.parse(content)
        val posts = (1..30).map { post(it, it - 1, if (it == 1) content else "回复", header(999)) }
        val page = prepareRenderData(posts, mapOf("1" to "用户甲"))
        val opening = page.getValue("1")
        assertEquals(161, raw.size)
        assertEquals(81, opening.body.size)
        assertEquals(raw.filterNot { it is PostBlock.Text && it.text.isBlank() }, opening.openingChunks.flatten())
        assertEquals(21, opening.openingChunks.size)
        assertEquals(PostBlock.ReplyTo("用户甲", null), opening.signature.single())
        for (floor in page.values) assertSame(opening.signature, floor.signature)
        val other = prepareRenderData(posts, mapOf("1" to "用户乙"))
        assertEquals(PostBlock.ReplyTo("用户乙", null), other.getValue("1").signature.single())
    }
}
