package com.cadentelite.cadence.lyrics

import org.w3c.dom.Element
import org.w3c.dom.Node
import javax.xml.parsers.DocumentBuilderFactory

data class Word(val startMs: Long, val endMs: Long, val text: String)

data class Line(
    val startMs: Long,
    val text: String,
    val words: List<Word> = emptyList(),
    val endMs: Long = 0,
    /** A second singer, shown on the opposite side. */
    val second: Boolean = false,
)

/**
 * Every provider is converted into one stored format: LRC, optionally with per word tags
 * `[mm:ss.cc]v2:<mm:ss.cc>word <mm:ss.cc>word <mm:ss.cc>`.
 */
object LyricsFormat {
    private val lineTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")

    private fun millis(m: MatchResult): Long {
        val (min, sec, frac) = m.destructured
        val f = if (frac.isEmpty()) 0L else frac.padEnd(3, '0').take(3).toLong()
        return min.toLong() * 60_000 + sec.toLong() * 1000 + f
    }

    private fun stamp(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return "%02d:%02d.%03d".format(java.util.Locale.ROOT, t / 60_000, (t / 1000) % 60, t % 1000)
    }

    fun parse(lrc: String): List<Line> {
        val out = ArrayList<Line>()
        lrc.lineSequence().forEach { raw ->
            val tags = lineTag.findAll(raw).toList()
            if (tags.isEmpty()) return@forEach
            var body = raw.substring(tags.last().range.last + 1).trim()
            val second = body.startsWith("v2:")
            body = body.removePrefix("v2:").removePrefix("v1:")
            val marks = wordTag.findAll(body).toList()
            val words = marks.mapIndexedNotNull { i, mark ->
                val next = marks.getOrNull(i + 1)
                val text = body.substring(mark.range.last + 1, next?.range?.first ?: body.length)
                if (text.isBlank()) null
                else Word(millis(mark), next?.let(::millis) ?: (millis(mark) + 600), text)
            }
            val text = if (words.isEmpty()) body.replace(wordTag, "").trim() else words.joinToString("") { it.text }.trim()
            tags.forEach { out.add(Line(millis(it), text, words, words.lastOrNull()?.endMs ?: 0, second)) }
        }
        out.sortBy { it.startMs }
        return out.mapIndexed { i, l -> if (l.endMs > 0) l else l.copy(endMs = out.getOrNull(i + 1)?.startMs ?: (l.startMs + 5000)) }
    }

    fun write(lines: List<Line>): String = lines.joinToString("\n") { line ->
        val body = if (line.words.isEmpty()) line.text
        else line.words.joinToString("") { "<${stamp(it.startMs)}>${it.text}" } + "<${stamp(line.words.last().endMs)}>"
        "[${stamp(line.startMs)}]" + (if (line.second) "v2:" else "") + body
    }

    /** "1:02.5", "00:01:02.500" or "62.5" to milliseconds. */
    fun clock(value: String): Long? {
        if (value.isBlank()) return null
        var seconds = 0.0
        for (part in value.trim().removeSuffix("s").split(':')) seconds = seconds * 60 + (part.toDoubleOrNull() ?: return null)
        return (seconds * 1000).toLong()
    }

    /** Timed text as used by Apple style word synced lyrics. */
    fun ttml(xml: String): List<Line> {
        val factory = DocumentBuilderFactory.newInstance()
        // Refuse document types so a hostile server cannot pull in external entities.
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        if (xml.contains("<!DOCTYPE", ignoreCase = true)) return emptyList()
        val doc = factory.newDocumentBuilder().parse(xml.byteInputStream())
        val paragraphs = doc.getElementsByTagName("p")
        var firstAgent: String? = null
        val lines = ArrayList<Line>()
        for (i in 0 until paragraphs.length) {
            val p = paragraphs.item(i) as Element
            val start = clock(p.getAttribute("begin")) ?: continue
            val end = clock(p.getAttribute("end")) ?: (start + 4000)
            val agent = p.getAttribute("ttm:agent")
            if (firstAgent == null && agent.isNotEmpty()) firstAgent = agent
            val words = ArrayList<Word>()
            val plain = StringBuilder()
            collect(p, words, plain)
            val text = if (words.isEmpty()) plain.toString().trim() else words.joinToString("") { it.text }.trim()
            if (text.isNotEmpty()) {
                lines.add(Line(start, text, words, end, agent.isNotEmpty() && agent != firstAgent && agent != "v1000"))
            }
        }
        return lines.sortedBy { it.startMs }
    }

    private fun collect(node: Node, words: MutableList<Word>, plain: StringBuilder) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.TEXT_NODE) {
                val text = child.nodeValue.orEmpty()
                plain.append(text)
                // Whitespace between two spans separates words.
                if (text.isNotEmpty() && text.isBlank() && words.isNotEmpty() && !words.last().text.endsWith(" ")) {
                    words[words.lastIndex] = words.last().let { it.copy(text = it.text + " ") }
                }
            } else if (child is Element) {
                val role = child.getAttribute("ttm:role")
                if (role == "x-translation" || role == "x-roman") continue
                val begin = clock(child.getAttribute("begin"))
                val nested = child.getElementsByTagName("span").length > 0
                if (begin != null && !nested) {
                    val text = child.textContent.orEmpty()
                    words.add(Word(begin, clock(child.getAttribute("end")) ?: (begin + 400), text))
                } else {
                    if (words.isNotEmpty() && !words.last().text.endsWith(" ")) {
                        words[words.lastIndex] = words.last().let { it.copy(text = it.text + " ") }
                    }
                    collect(child, words, plain)
                }
            }
        }
    }
}
