package com.prem.tejas.domain.conversation

import kotlin.math.ceil

/**
 * Lightweight token estimator used until `:ai-runtime` exposes a native tokenizer count API.
 *
 * All values returned by implementations are **conservative approximations**, NOT exact model
 * tokenizer counts.
 */
interface TokenEstimator {
    val isApproximate: Boolean get() = true

    /** Estimates tokens for raw text content alone (no chat-template message wrapper). */
    fun estimateTextTokens(text: String): Int

    /** Estimates tokens for a single chat message including role/delimiter overhead. */
    fun estimateMessageTokens(content: String): Int =
        if (content.isEmpty()) 0 else estimateTextTokens(content) + MESSAGE_OVERHEAD_TOKENS

    companion object {
        const val MESSAGE_OVERHEAD_TOKENS: Int = 6
    }
}

/**
 * Conservative cross-script heuristic estimator tuned for small local GGUF models
 * (Qwen2.5 / Llama 3.2).
 *
 * Rules:
 * - Empty string -> `0` tokens.
 * - ASCII prose (letters, digits, whitespace): ~`3.5` chars/token (matches TEJAS baseline).
 * - ASCII code punctuation / operators (`{}[]()<>;:=+-` and similar symbols): ~`1.5` chars/token.
 * - Non-ASCII BMP characters (Devanagari/Hindi, accented Latin, CJK, symbols): ~`1.25` tokens/char.
 * - Supplementary Unicode / emoji (surrogate pairs): ~`2.0` tokens/code point.
 *
 * Limitation: Cannot account for model-specific BPE merge tables, special tokens, or exact
 * subword splits on arbitrary code/URLs. Pair with an explicit safety margin.
 */
class ConservativeTokenEstimator : TokenEstimator {

    override fun estimateTextTokens(text: String): Int {
        if (text.isEmpty()) return 0

        var proseChars = 0
        var punctChars = 0
        var nonAsciiChars = 0
        var emojiCodePoints = 0
        var i = 0
        val len = text.length
        while (i < len) {
            val ch = text[i]
            when {
                Character.isHighSurrogate(ch) && i + 1 < len && Character.isLowSurrogate(text[i + 1]) -> {
                    // Supplementary code point (e.g., emoji)
                    emojiCodePoints++
                    i += 2
                    continue
                }
                ch.code <= 0x7F -> {
                    if (ch.isLetterOrDigit() || ch.isWhitespace()) {
                        proseChars++
                    } else {
                        punctChars++
                    }
                }
                else -> {
                    // Devanagari, accented scripts, CJK, currency/math symbols
                    nonAsciiChars++
                }
            }
            i++
        }

        val score = (proseChars / ASCII_PROSE_CHARS_PER_TOKEN) +
            (punctChars / ASCII_PUNCTUATION_CHARS_PER_TOKEN) +
            (nonAsciiChars * NON_ASCII_TOKENS_PER_CHAR) +
            (emojiCodePoints * EMOJI_TOKENS_PER_CODEPOINT)
        return ceil(score).toInt().coerceAtLeast(1)
    }

    companion object {
        const val ASCII_PROSE_CHARS_PER_TOKEN: Double = 3.5
        const val ASCII_PUNCTUATION_CHARS_PER_TOKEN: Double = 1.5
        const val NON_ASCII_TOKENS_PER_CHAR: Double = 1.25
        const val EMOJI_TOKENS_PER_CODEPOINT: Double = 2.0
    }
}

