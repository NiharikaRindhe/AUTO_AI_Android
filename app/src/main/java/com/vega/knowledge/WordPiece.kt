package com.vega.knowledge

import java.text.Normalizer

/**
 * BERT's uncased word-piece tokenizer, as Hugging Face's tokenizer.json for bge-small-en-v1.5 does it:
 * clean the text, lowercase, drop accents, split on spaces and punctuation, then split each word into the
 * longest pieces found in the vocabulary ("defogging" -> "def", "##og", "##ging").
 * ManualCardsTest checks the ids against Hugging Face's for every test question.
 */
class WordPiece(vocab: List<String>, private val maxTokens: Int = 64) {
    private val ids = vocab.withIndex().associate { (i, w) -> w to i }
    private val unk = id("[UNK]")
    private val cls = id("[CLS]")
    private val sep = id("[SEP]")

    private fun id(token: String) = requireNotNull(ids[token]) { "vocab has no $token" }

    /** [CLS] pieces… [SEP], at most [maxTokens] ids. */
    fun encode(text: String): LongArray {
        val pieces = ArrayList<Int>()
        for (word in words(text)) {
            pieces += pieces(word)
            if (pieces.size >= maxTokens - 2) break
        }
        val body = pieces.take(maxTokens - 2)
        return LongArray(body.size + 2).also { out ->
            out[0] = cls.toLong()
            body.forEachIndexed { i, p -> out[i + 1] = p.toLong() }
            out[out.size - 1] = sep.toLong()
        }
    }

    private fun words(text: String): List<String> {
        val clean = StringBuilder()
        for (ch in text) {
            val code = ch.code
            when {
                code == 0 || code == 0xFFFD || isControl(ch) -> {}
                ch.isWhitespace() || ch == ' ' -> clean.append(' ')
                else -> clean.append(ch)
            }
        }
        val folded = Normalizer.normalize(clean.toString().lowercase(), Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        val out = ArrayList<String>()
        val word = StringBuilder()
        fun flush() { if (word.isNotEmpty()) { out += word.toString(); word.clear() } }
        for (ch in folded) {
            when {
                ch == ' ' -> flush()
                isPunctuation(ch) -> { flush(); out += ch.toString() }
                else -> word.append(ch)
            }
        }
        flush()
        return out
    }

    private fun pieces(word: String): List<Int> {
        if (word.length > 100) return listOf(unk)
        val out = ArrayList<Int>()
        var start = 0
        while (start < word.length) {
            var end = word.length
            var found = -1
            while (start < end) {
                val piece = (if (start > 0) "##" else "") + word.substring(start, end)
                val id = ids[piece]
                if (id != null) { found = id; break }
                end--
            }
            if (found < 0) return listOf(unk)
            out += found
            start = end
        }
        return out
    }

    private fun isControl(ch: Char): Boolean {
        if (ch == '\t' || ch == '\n' || ch == '\r') return false
        val t = Character.getType(ch)
        return t == Character.CONTROL.toInt() || t == Character.FORMAT.toInt()
    }

    private fun isPunctuation(ch: Char): Boolean {
        val c = ch.code
        if (c in 33..47 || c in 58..64 || c in 91..96 || c in 123..126) return true
        return when (Character.getType(ch).toByte()) {
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
            Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
            Character.OTHER_PUNCTUATION -> true
            else -> false
        }
    }
}
