package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Collections
import java.util.Locale

/** Durable, bounded semantic almanac for saved roles only; no raw HTML. */
class HomebrewArticleStore(c: Context) {
    private val context = c.applicationContext

    private fun file(id: String): File = try {
        val bytes = MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8))
        val key = bytes.joinToString("") { String.format(Locale.ROOT,"%02x",it.toInt() and 255) }
        File(File(context.filesDir,"saved-homebrew-almanac"),"$key.json")
    } catch (e: Exception) { throw IllegalStateException(e) }

    fun has(id: String) = synchronized(LOCK) { file(id).isFile }
    fun remove(id: String) = synchronized(LOCK) { AtomicFile(file(id)).delete() }

    fun put(id: String, article: HomebrewArticle?): Boolean {
        if (article == null) return false
        synchronized(LOCK) {
            try {
                val f = file(id)
                val parent = f.parentFile ?: return false
                if (!parent.isDirectory && !parent.mkdirs()) return false
                val bytes = encode(article).toString().toByteArray(Charsets.UTF_8)
                if (bytes.size > MAX_BYTES) return false
                val atomic = AtomicFile(f)
                var out: FileOutputStream? = null
                try {
                    out = atomic.startWrite()
                    out.write(bytes)
                    atomic.finishWrite(out)
                    return true
                } catch (_: Exception) {
                    if (out != null) atomic.failWrite(out)
                    return false
                }
            } catch (_: Exception) { return false }
        }
    }

    fun get(id: String, expectedSource: String): HomebrewArticle? = synchronized(LOCK) {
        try {
            val f = file(id)
            if (!f.isFile || f.length() <= 0 || f.length() > MAX_BYTES) return@synchronized null
            val bytes = AtomicFile(f).readFully()
            val article = decode(JSONObject(String(bytes, Charsets.UTF_8)))
            article.takeIf { URI.create(it.source).path == URI.create(expectedSource).path }
        } catch (_: Exception) { null }
    }

    companion object {
        private const val MAX_BYTES = 384*1024
        private val LOCK = Any()
        private fun clean(value: String?, limit: Int) = HomebrewArticle.clean(value,limit)
        private fun <T> snapshot(values: Collection<T>): List<T> = Collections.unmodifiableList(ArrayList(values))

        @JvmStatic @Throws(JSONException::class)
        fun encode(a: HomebrewArticle): JSONObject {
            val root = JSONObject().put("source",a.source).put("title",a.title)
                .put("ability",a.ability).put("quote",a.quote).put("commentsKnown",a.commentsKnown)
                .put("commentsLazy",a.commentsLazy)
            val sections = JSONArray()
            val fields = JSONArray()
            val comments = JSONArray()
            for (s in a.sections) {
                val blocks = JSONArray()
                for (b in s.blocks()) blocks.put(JSONObject().put("kind",b.kind().name)
                    .put("text",b.text()).put("bold",JSONArray(b.bold()))
                    .put("italic",JSONArray(b.italic())).put("links",encodeLinks(b.links())))
                sections.put(JSONObject().put("title",s.title()).put("blocks",blocks))
            }
            for (f in a.fields) fields.put(JSONObject().put("title",f.title()).put("text",f.text())
                .put("links",encodeLinks(f.links())))
            for (c in a.comments) comments.put(JSONObject().put("author",c.author())
                .put("date",c.date()).put("text",c.text()).put("depth",c.depth()))
            return root.put("sections",sections).put("fields",fields).put("comments",comments)
        }

        @JvmStatic @Throws(JSONException::class)
        fun encodeLinks(links: List<HomebrewArticle.Link>): JSONArray = JSONArray().also { arr ->
            for (link in links) arr.put(JSONObject().put("label",link.label()).put("url",link.url()))
        }

        @JvmStatic fun strs(a: JSONArray?): List<String> {
            val out = ArrayList<String>()
            if (a != null) for (i in 0 until minOf(24,a.length())) {
                val s = clean(a.optString(i),160)
                if (s.isNotEmpty()) out.add(s)
            }
            return snapshot(out)
        }

        @JvmStatic fun readLinks(a: JSONArray?, source: URI): List<HomebrewArticle.Link> {
            val out = ArrayList<HomebrewArticle.Link>()
            if (a != null) for (i in 0 until minOf(12,a.length())) {
                val x = a.optJSONObject(i) ?: continue
                val url = HomebrewArticle.link(x.optString("url"),source)
                val label = clean(x.optString("label"),160)
                if (url.isNotEmpty() && label.isNotEmpty()) out.add(HomebrewArticle.Link(label,url))
            }
            return snapshot(out)
        }

        @JvmStatic @Throws(JSONException::class)
        fun decode(root: JSONObject): HomebrewArticle {
            val uri = HomebrewCatalog.pageUri(root.getString("source"))
            val sections = ArrayList<HomebrewArticle.Section>()
            val fields = ArrayList<HomebrewArticle.Field>()
            val comments = ArrayList<HomebrewArticle.Comment>()
            var count = 0
            var chars = 0
            root.optJSONArray("sections")?.let { secs ->
                for (i in 0 until minOf(HomebrewArticle.MAX_SECTIONS,secs.length())) {
                    val s = secs.optJSONObject(i) ?: continue
                    val blocks = ArrayList<HomebrewArticle.Block>()
                    s.optJSONArray("blocks")?.let { bs ->
                        for (n in 0 until bs.length()) {
                            if (count >= HomebrewArticle.MAX_BLOCKS || chars >= HomebrewArticle.MAX_TEXT) break
                            val b = bs.optJSONObject(n) ?: continue
                            val value = clean(b.optString("text"),minOf(6000,HomebrewArticle.MAX_TEXT-chars))
                            if (value.isEmpty()) continue
                            val kind = try { HomebrewArticle.Kind.valueOf(b.optString("kind")) }
                                catch (_: Exception) { continue }
                            chars += value.length
                            count++
                            blocks.add(HomebrewArticle.Block(kind,value,strs(b.optJSONArray("bold")),
                                strs(b.optJSONArray("italic")),readLinks(b.optJSONArray("links"),uri)))
                        }
                    }
                    if (blocks.isNotEmpty()) sections.add(HomebrewArticle.Section(clean(s.optString("title"),160),snapshot(blocks)))
                }
            }
            root.optJSONArray("fields")?.let { fs ->
                for (i in 0 until minOf(24,fs.length())) {
                    val f = fs.optJSONObject(i) ?: continue
                    fields.add(HomebrewArticle.Field(clean(f.optString("title"),80),clean(f.optString("text"),800),
                        readLinks(f.optJSONArray("links"),uri)))
                }
            }
            root.optJSONArray("comments")?.let { cs ->
                for (i in 0 until minOf(50,cs.length())) {
                    val c = cs.optJSONObject(i) ?: continue
                    comments.add(HomebrewArticle.Comment(clean(c.optString("author"),160),clean(c.optString("date"),100),
                        clean(c.optString("text"),4000),c.optInt("depth").coerceIn(0,3)))
                }
            }
            return HomebrewArticle(uri.toString(),clean(root.optString("title"),240),clean(root.optString("ability"),4000),
                clean(root.optString("quote"),1200),sections,fields,comments,
                root.optBoolean("commentsKnown"),root.optBoolean("commentsLazy"),null)
        }
    }
}
