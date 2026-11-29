package com.offcalls

import com.offcalls.data.sync.FetchResult
import com.offcalls.data.sync.HttpFetcher
import com.offcalls.data.sync.Payload
import java.io.InputStream

/** Phonebook JSON builders for instrumented tests (same wire format as 接口文档 §3). */
object TestPayloads {
    fun contact(id: String, name: String, phone: String) =
        """{"id":"$id","name":"$name","organization":"示例科技 / 测试","phones":["$phone"]}"""

    fun v1(vararg contacts: String) = """{"schema_version":1,"contacts":[${contacts.joinToString(",")}]}"""

    fun shard(vararg contacts: String) = """{"contacts":[${contacts.joinToString(",")}]}"""

    fun sha(text: String): String = Payload.hex(Payload.sha256().digest(text.toByteArray()))

    /** Manifest whose shard `i` lives at `s/i.json` next to it. */
    fun manifest(shards: List<String>) = """{"schema_version":2,"shards":[${
        shards.mapIndexed { i, text ->
            """{"id":$i,"path":"s/$i.json","sha256":"${sha(text)}","count":${text.split("\"id\"").size - 1}}"""
        }.joinToString(",")
    }]}"""
}

/** URL → body supplier (null body = 404). A supplier may block, to hold a sync at a known point. */
class ScriptedFetcher(private val routes: Map<String, () -> String?>) : HttpFetcher {
    override fun <T> fetch(
        url: String,
        etag: String?,
        lastModified: String?,
        maxBytes: Long,
        consume: (InputStream) -> T,
    ): FetchResult<T> {
        val body = routes[url]?.invoke() ?: return FetchResult.HttpError(404)
        return FetchResult.Ok(Payload.open(body.byteInputStream(), maxBytes).use(consume), etag = null)
    }
}
