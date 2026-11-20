package com.readlearn.app.content

import java.security.MessageDigest

/**
 * Flow: a background file splits into topics by `###` headings, key metadata lines carry source and linking rules.
 * Rule: the parser never invents facts; only recorded source text and user-supplied link rules enter the database.
 */
class BackgroundParser {

    private val topicHeading = Regex("^###\\s+(.+)$")
    private val metaLine = Regex("^(来源|链接|关键词|范围)\\s*[:：]\\s*(.+)$")

    fun parse(markdown: String): List<ParsedBackground> {
        val backgrounds = mutableListOf<ParsedBackground>()
        var topic: String? = null
        val meta = mutableMapOf<String, String>()
        val body = mutableListOf<String>()

        fun finish() {
            val currentTopic = topic?.trim().orEmpty()
            if (currentTopic.isBlank()) return
            val keywords = splitList(meta["关键词"])
            backgrounds += ParsedBackground(
                background = LearningBackground(
                    id = backgroundId(currentTopic),
                    topic = currentTopic,
                    body = body.joinToString("\n").trim(),
                    sourceLabel = meta["来源"]?.trim().orEmpty(),
                    sourceUrl = meta["链接"]?.trim().orEmpty(),
                ),
                scope = meta["范围"]?.trim().orEmpty(),
                keywords = keywords,
            )
        }

        markdown.replace("\r\n", "\n").split('\n').forEach { rawLine ->
            val line = rawLine.trim().removePrefix(">").trim()
            when {
                topicHeading.matches(line) -> {
                    finish()
                    topic = topicHeading.matchEntire(line)?.groupValues?.get(1)?.trim()
                    meta.clear()
                    body.clear()
                }

                topic != null -> {
                    val match = metaLine.matchEntire(line)
                    if (match != null && body.isEmpty()) {
                        meta[match.groupValues[1]] = match.groupValues[2].trim()
                    } else if (line.isNotEmpty()) {
                        body += line
                    }
                }
            }
        }
        finish()
        return backgrounds
    }

    companion object {
        fun backgroundId(topic: String): String {
            val digest = MessageDigest
                .getInstance("SHA-256")
                .digest(topic.toByteArray(Charsets.UTF_8))
                .joinToString("") { byte -> "%02x".format(byte) }
            return "bg-${digest.take(12)}"
        }

        fun splitList(value: String?): List<String> = value
            ?.split(',', '，', '、', ';', '；')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
    }
}
