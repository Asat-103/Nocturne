package com.pocketgrimoire.v2.nativeapp

import org.jsoup.nodes.Element
import java.net.URI
import java.util.Collections

/** Semantic selected public almanac: bounded, passive data and no recursive fetches. */
class HomebrewArticle(
    @JvmField val source: String,
    @JvmField val title: String,
    @JvmField val ability: String,
    @JvmField val quote: String,
    sections: List<Section>, fields: List<Field>, comments: List<Comment>,
    @JvmField val commentsKnown: Boolean,
    @JvmField val commentsLazy: Boolean,
    @JvmField val preview: HomebrewCatalog.Preview?
) {
    enum class Kind { PARAGRAPH, BULLET, NUMBER, EXAMPLE, QUOTE, TABLE }

    data class Link(private val label: String, private val url: String) {
        fun label() = label
        fun url() = url
    }
    data class Block(private val kind: Kind, private val text: String, private val bold: List<String>,
                     private val italic: List<String>, private val links: List<Link>) {
        fun kind() = kind
        fun text() = text
        fun bold() = bold
        fun italic() = italic
        fun links() = links
    }
    data class Section(private val title: String, private val blocks: List<Block>) {
        fun title() = title
        fun blocks() = blocks
    }
    data class Field(private val title: String, private val text: String, private val links: List<Link>) {
        fun title() = title
        fun text() = text
        fun links() = links
    }
    data class Comment(private val author: String, private val date: String, private val text: String, private val depth: Int) {
        fun author() = author
        fun date() = date
        fun text() = text
        fun depth() = depth
    }

    @JvmField val sections: List<Section> = immutable(sections)
    @JvmField val fields: List<Field> = immutable(fields)
    @JvmField val comments: List<Comment> = immutable(comments)

    class Cache {
        private data class Item(val article: HomebrewArticle, val at: Long)
        private val values = LinkedHashMap<String, Item>(6,.75f,true)

        @Synchronized fun get(source: String): HomebrewArticle? {
            val item = values[source] ?: return null
            val age = System.currentTimeMillis() - item.at
            if (age < 0 || age > 15*60_000L) { values.remove(source); return null }
            return item.article
        }
        @Synchronized fun put(article: HomebrewArticle) {
            values[article.source] = Item(article,System.currentTimeMillis())
            while (values.size > 4) values.remove(values.keys.first())
        }
    }

    companion object {
        const val MAX_HTML = 512*1024
        const val MAX_TEXT = 64_000
        const val MAX_BLOCKS = 180
        const val MAX_SECTIONS = 32
        @JvmField val CACHE = Cache()
        private fun <T> immutable(input: Collection<T>): List<T> = Collections.unmodifiableList(ArrayList(input))
        @JvmStatic fun clean(s: String?, max: Int) = HomebrewArticleParser.clean(s,max)
        @JvmStatic fun hidden(e: Element) = HomebrewArticleParser.hidden(e)
        @JvmStatic fun link(raw: String?, base: URI) = HomebrewArticleParser.link(raw,base)
        @JvmStatic fun links(e: Element, base: URI) = HomebrewArticleParser.links(e,base)
        @JvmStatic fun emphasis(e: Element, selector: String) = HomebrewArticleParser.emphasis(e,selector)
        @JvmStatic fun parse(html: String?, url: String, preview: HomebrewCatalog.Preview?) =
            HomebrewArticleParser.parse(html,url,preview)
    }
}
