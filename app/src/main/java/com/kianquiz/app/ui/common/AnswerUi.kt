package com.kianquiz.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kianquiz.app.domain.ExplanationSectionKind
import com.kianquiz.app.domain.SafeExplanation
import com.kianquiz.app.domain.TextBlock
import com.kianquiz.app.domain.TextRun
import com.kianquiz.app.ui.theme.KianQuizType

/** Visual state of an answer option row. */
enum class OptionStatus { IDLE, SELECTED, CORRECT, WRONG }

/**
 * Polished answer option row: rounded bordered card, circular letter badge, optional status chip
 * and optional strike (elimination) button. [onClick] = null renders a read-only row (review).
 */
@Composable
fun OptionRow(
    letter: String,
    text: String,
    status: OptionStatus,
    modifier: Modifier = Modifier,
    struck: Boolean = false,
    onClick: (() -> Unit)? = null,
    onStrike: (() -> Unit)? = null,
    strikeDescription: String? = null,
    chip: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val background = when (status) {
        OptionStatus.IDLE -> colors.surface
        OptionStatus.SELECTED -> colors.secondaryContainer
        OptionStatus.CORRECT -> colors.primaryContainer
        OptionStatus.WRONG -> colors.errorContainer
    }
    val borderColor = when (status) {
        OptionStatus.IDLE -> colors.outlineVariant
        OptionStatus.SELECTED -> colors.primary
        OptionStatus.CORRECT -> colors.primary
        OptionStatus.WRONG -> colors.error
    }
    val badgeBackground = when (status) {
        OptionStatus.IDLE -> colors.surfaceVariant
        OptionStatus.SELECTED -> colors.primary
        OptionStatus.CORRECT -> colors.primary
        OptionStatus.WRONG -> colors.error
    }
    val badgeForeground = when (status) {
        OptionStatus.IDLE -> colors.onSurfaceVariant
        OptionStatus.SELECTED, OptionStatus.CORRECT -> colors.onPrimary
        OptionStatus.WRONG -> colors.onError
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (struck) 0.5f else 1f)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                .clip(CircleShape)
                .background(badgeBackground)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                letter,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = badgeForeground,
                maxLines = 1
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text,
                style = KianQuizType.option,
                textDecoration = if (struck) TextDecoration.LineThrough else TextDecoration.None
            )
            if (chip != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) { chip() }
            }
        }
        if (onStrike != null) {
            IconButton(
                onClick = onStrike,
                modifier = Modifier
                    .size(36.dp)
                    .then(
                        if (strikeDescription != null) {
                            Modifier.semantics { contentDescription = strikeDescription }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Icon(
                    Icons.Filled.Block,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** Small pill shown on an option after answering: «پاسخ درست» or «انتخاب شما». */
@Composable
fun OptionChip(label: String, positive: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tint = if (positive) colors.primary else colors.error
    Surface(shape = RoundedCornerShape(50), color = colors.surface, border = BorderStroke(1.dp, tint)) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                if (positive) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
        }
    }
}

private val GoldenBgLight = Color(0xFFFEF9C3)
private val GoldenBorderLight = Color(0xFFEAB308)
private val GoldenTextLight = Color(0xFF713F12)
private val GoldenBgDark = Color(0xFF332910)
private val GoldenBorderDark = Color(0xFFCA8A04)
private val GoldenTextDark = Color(0xFFFDE047)

/**
 * Renders an authored explanation as polished cards: plain text gets a «پاسخ تشریحی» card,
 * 💡 تحلیل بالینی and 🔍 بررسی سایر گزینه‌ها get titled section cards, and 💎 نکتهٔ طلایی gets
 * a golden accent card (like the original HTML prototype).
 */
@Composable
fun ExplanationSections(raw: String, modifier: Modifier = Modifier) {
    val sections = remember(raw) { SafeExplanation.parseSections(raw) }
    if (sections.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        sections.forEach { section ->
            when (section.kind) {
                ExplanationSectionKind.GOLDEN -> GoldenTipCard(section.blocks)
                ExplanationSectionKind.CLINICAL -> ExplanationSectionCard("تحلیل بالینی", Icons.Filled.Lightbulb, section.blocks)
                ExplanationSectionKind.OTHERS -> ExplanationSectionCard("بررسی سایر گزینه‌ها", Icons.AutoMirrored.Filled.ManageSearch, section.blocks)
                ExplanationSectionKind.PLAIN -> ExplanationSectionCard("پاسخ تشریحی", Icons.AutoMirrored.Filled.Notes, section.blocks)
            }
        }
    }
}

@Composable
private fun ExplanationSectionCard(title: String, icon: ImageVector, blocks: List<TextBlock>) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.primary)
            }
            blocks.forEach { block -> ExplanationBlockText(block, style = KianQuizType.explanation) }
        }
    }
}

@Composable
private fun GoldenTipCard(blocks: List<TextBlock>) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val background = if (dark) GoldenBgDark else GoldenBgLight
    val border = if (dark) GoldenBorderDark else GoldenBorderLight
    val foreground = if (dark) GoldenTextDark else GoldenTextLight
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = background,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(border))
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Diamond, contentDescription = null, tint = foreground, modifier = Modifier.size(18.dp))
                    Text(
                        "نکتهٔ طلایی",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = foreground
                    )
                }
                blocks.forEach { block ->
                    ExplanationBlockText(
                        block,
                        style = KianQuizType.explanation.copy(fontWeight = FontWeight.SemiBold),
                        color = foreground
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplanationBlockText(
    block: TextBlock,
    style: TextStyle,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    when (block) {
        is TextBlock.Paragraph -> RunsText(block.runs, style, color, modifier)
        is TextBlock.ListItem -> Row(modifier) {
            Text(block.marker + " ", style = style, color = color)
            RunsText(block.runs, style, color, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RunsText(runs: List<TextRun>, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val annotated = remember(runs) {
        buildAnnotatedString {
            runs.forEach { run ->
                withStyle(
                    SpanStyle(
                        fontWeight = if (run.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal
                    )
                ) { append(run.text) }
            }
        }
    }
    Text(annotated, style = style, color = color, modifier = modifier)
}

/** Inline correction note card shown under the explanation. */
@Composable
fun CorrectionNoteCard(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.tertiaryContainer,
        border = BorderStroke(1.dp, colors.tertiary.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.EditNote, contentDescription = null, tint = colors.onTertiaryContainer, modifier = Modifier.size(18.dp))
                Text(
                    "اصلاحیه",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onTertiaryContainer
                )
            }
            Text(text, style = KianQuizType.explanation, color = colors.onTertiaryContainer)
        }
    }
}
