package com.prem.tejas.ui.screens.assistant.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prem.tejas.ui.screens.assistant.markdown.MarkdownBlock
import com.prem.tejas.ui.screens.assistant.markdown.MarkdownInline
import com.prem.tejas.ui.screens.assistant.markdown.MarkdownParser
import com.prem.tejas.ui.theme.TejasTheme

private const val LINK_TAG = "MARKDOWN_URL"

@Composable
fun AssistantMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val uriHandler = LocalUriHandler.current
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }

    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 15.sp,
        lineHeight = 22.5.sp,
        letterSpacing = 0.1.sp,
        color = MaterialTheme.colorScheme.onBackground
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        2 -> MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        else -> MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    InlineMarkdownText(
                        inlines = block.inlines,
                        style = headingStyle,
                        codeBg = colors.surfaceContainerHigh,
                        codeFg = colors.accentPrimary,
                        linkColor = colors.accentPrimary,
                        onLinkClick = { url -> runCatching { uriHandler.openUri(url) } },
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    InlineMarkdownText(
                        inlines = block.inlines,
                        style = bodyStyle,
                        codeBg = colors.surfaceContainerHigh,
                        codeFg = colors.accentPrimary,
                        linkColor = colors.accentPrimary,
                        onLinkClick = { url -> runCatching { uriHandler.openUri(url) } }
                    )
                }

                is MarkdownBlock.UnorderedListItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = bodyStyle.copy(
                                fontWeight = FontWeight.Bold,
                                color = colors.accentPrimary
                            ),
                            modifier = Modifier.width(16.dp)
                        )
                        InlineMarkdownText(
                            inlines = block.inlines,
                            style = bodyStyle,
                            codeBg = colors.surfaceContainerHigh,
                            codeFg = colors.accentPrimary,
                            linkColor = colors.accentPrimary,
                            onLinkClick = { url -> runCatching { uriHandler.openUri(url) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.OrderedListItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            style = bodyStyle.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentPrimary
                            ),
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        InlineMarkdownText(
                            inlines = block.inlines,
                            style = bodyStyle,
                            codeBg = colors.surfaceContainerHigh,
                            codeFg = colors.accentPrimary,
                            linkColor = colors.accentPrimary,
                            onLinkClick = { url -> runCatching { uriHandler.openUri(url) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(
                                color = colors.surfaceContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(colors.accentPrimary.copy(alpha = 0.8f))
                        )
                        InlineMarkdownText(
                            inlines = block.inlines,
                            style = bodyStyle.copy(
                                color = colors.textSecondary,
                                fontStyle = FontStyle.Italic
                            ),
                            codeBg = colors.surfaceContainerHigh,
                            codeFg = colors.accentPrimary,
                            linkColor = colors.accentPrimary,
                            onLinkClick = { url -> runCatching { uriHandler.openUri(url) } },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceContainerHigh,
                        border = BorderStroke(0.5.dp, colors.borderSubtle)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (!block.language.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.surfaceContainer)
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = block.language,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            SelectionContainer {
                                Text(
                                    text = block.code,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(12.dp)
                                )
                            }
                        }
                    }
                }

                MarkdownBlock.HorizontalRule -> {
                    HorizontalDivider(
                        color = colors.borderSubtle,
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun InlineMarkdownText(
    inlines: List<MarkdownInline>,
    style: TextStyle,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasLinks = remember(inlines) { containsLink(inlines) }
    val annotated = remember(inlines, codeBg, codeFg, linkColor) {
        buildAnnotatedString {
            appendInlines(
                inlines = inlines,
                codeBg = codeBg,
                codeFg = codeFg,
                linkColor = linkColor
            )
        }
    }

    if (hasLinks) {
        ClickableText(
            text = annotated,
            style = style,
            modifier = modifier,
            onClick = { offset ->
                annotated.getStringAnnotations(tag = LINK_TAG, start = offset, end = offset)
                    .firstOrNull()
                    ?.let { onLinkClick(it.item) }
            }
        )
    } else {
        SelectionContainer(modifier = modifier) {
            Text(
                text = annotated,
                style = style
            )
        }
    }
}

private fun containsLink(inlines: List<MarkdownInline>): Boolean = inlines.any {
    when (it) {
        is MarkdownInline.Link -> true
        is MarkdownInline.Bold -> containsLink(it.children)
        is MarkdownInline.Italic -> containsLink(it.children)
        is MarkdownInline.BoldItalic -> containsLink(it.children)
        else -> false
    }
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MarkdownInline>,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color
) {
    inlines.forEach { inline ->
        when (inline) {
            is MarkdownInline.Text -> append(inline.text)
            is MarkdownInline.Bold -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                appendInlines(inline.children, codeBg, codeFg, linkColor)
                pop()
            }
            is MarkdownInline.Italic -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                appendInlines(inline.children, codeBg, codeFg, linkColor)
                pop()
            }
            is MarkdownInline.BoldItalic -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic))
                appendInlines(inline.children, codeBg, codeFg, linkColor)
                pop()
            }
            is MarkdownInline.InlineCode -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        color = codeFg,
                        background = codeBg
                    )
                )
                append(" ${inline.code} ")
                pop()
            }
            is MarkdownInline.Link -> {
                val start = length
                pushStyle(
                    SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline
                    )
                )
                append(inline.label)
                pop()
                addStringAnnotation(tag = LINK_TAG, annotation = inline.url, start = start, end = length)
            }
        }
    }
}

