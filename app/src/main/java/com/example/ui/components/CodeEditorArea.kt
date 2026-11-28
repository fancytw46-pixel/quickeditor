package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.EditorVisualTransformation
import com.example.domain.engine.SyntaxHighlighter
import com.example.domain.engine.SyntaxIssue
import com.example.domain.model.CodeLanguage
import com.example.domain.model.EditorFont
import com.example.domain.model.FoldBlock
import com.example.domain.model.SearchMatch
import com.example.ui.theme.LocalEditorPalette
import com.example.ui.theme.toComposeFontFamily
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun CodeEditorArea(
  value: TextFieldValue,
  onValueChange: (TextFieldValue) -> Unit,
  language: CodeLanguage,
  font: EditorFont,
  fontSizeSp: Float,
  wordWrap: Boolean,
  showInvisibles: Boolean,
  isReadOnly: Boolean,
  bracketPair: Pair<Int, Int>?,
  searchMatches: List<SearchMatch>,
  activeMatchIndex: Int,
  foldBlocks: List<FoldBlock>,
  foldedStartLines: Set<Int>,
  syntaxIssues: List<SyntaxIssue> = emptyList(),
  onToggleFold: (Int) -> Unit,
  onPinchZoom: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  val fontFamily = font.toComposeFontFamily()
  val verticalScroll = rememberScrollState()
  val horizontalScroll = rememberScrollState()
  var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
  var showZoomBadge by remember { mutableStateOf(false) }
  var lastFontSize by remember { mutableFloatStateOf(fontSizeSp) }

  LaunchedEffect(fontSizeSp) {
    if (fontSizeSp != lastFontSize) {
      lastFontSize = fontSizeSp
      showZoomBadge = true
      delay(1100L)
      showZoomBadge = false
    }
  }

  val textStyle =
    remember(fontFamily, fontSizeSp, palette.textPrimary) {
      TextStyle(
        fontFamily = fontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.48f).sp,
        color = palette.textPrimary,
      )
    }

  val visualTransformation =
    remember(
      language,
      palette,
      showInvisibles,
      bracketPair,
      searchMatches,
      activeMatchIndex,
      foldBlocks,
      foldedStartLines,
      syntaxIssues,
    ) {
      EditorVisualTransformation(
        language = language,
        palette = palette,
        showInvisibles = showInvisibles,
        bracketPair = bracketPair,
        searchMatches = searchMatches,
        activeMatchIndex = activeMatchIndex,
        foldBlocks = foldBlocks,
        foldedStartLines = foldedStartLines,
        syntaxIssues = syntaxIssues,
      )
    }

  val errorLineNumbers =
    remember(syntaxIssues) { syntaxIssues.map { it.lineNumber - 1 }.toSet() }

  val lineStarts = remember(value.text) { SyntaxHighlighter.buildLineStarts(value.text) }
  val totalLines = lineStarts.size
  val activeLogicalLine =
    remember(lineStarts, value.selection.start) {
      SyntaxHighlighter.findLineForOffset(lineStarts, value.selection.start)
    }

  val foldStartMap = remember(foldBlocks) { foldBlocks.associateBy { it.startLine } }

  // Determine which logical lines are visible (excluding hidden folded lines)
  val visibleLogicalLines =
    remember(totalLines, foldBlocks, foldedStartLines) {
      if (foldedStartLines.isEmpty()) {
        (0 until totalLines).toList()
      } else {
        val hidden = BooleanArray(totalLines)
        for (block in foldBlocks) {
          if (block.startLine in foldedStartLines) {
            for (ln in (block.startLine + 1)..minOf(block.endLine, totalLines - 1)) {
              hidden[ln] = true
            }
          }
        }
        (0 until totalLines).filter { !hidden[it] }
      }
    }

  // Auto-scroll vertically to keep cursor line visible when jumping or when keyboard resizes viewport
  LaunchedEffect(value.selection.start, textLayoutResult, verticalScroll.viewportSize) {
    val layout = textLayoutResult ?: return@LaunchedEffect
    val transformedOffset =
      visualTransformation.filter(androidx.compose.ui.text.AnnotatedString(value.text))
        .offsetMapping
        .originalToTransformed(value.selection.start)
        .coerceIn(0, layout.layoutInput.text.length)
    val visualLine = layout.getLineForOffset(transformedOffset)
    val lineTop = layout.getLineTop(visualLine).toInt()
    val lineBottom = layout.getLineBottom(visualLine).toInt()
    val viewportHeight = verticalScroll.viewportSize
    if (viewportHeight > 0) {
      val currentTop = verticalScroll.value
      val currentBottom = currentTop + viewportHeight
      if (lineTop < currentTop) {
        verticalScroll.animateScrollTo(maxOf(0, lineTop - 40))
      } else if (lineBottom > currentBottom) {
        verticalScroll.animateScrollTo(maxOf(0, lineBottom - viewportHeight + 60))
      }
    }
  }

  val gutterWidth =
    remember(totalLines, fontSizeSp) {
      val digits = totalLines.toString().length.coerceAtLeast(2)
      ((digits * (fontSizeSp * 0.65f)) + 26f).dp
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(palette.background)
        .pointerInput(Unit) {
          awaitPointerEventScope {
            var prevDistance: Float? = null
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val pressed = event.changes.filter { it.pressed }
              if (pressed.size >= 2) {
                val p1 = pressed[0].position
                val p2 = pressed[1].position
                val dist = hypot((p1.x - p2.x).toDouble(), (p1.y - p2.y).toDouble()).toFloat()
                if (prevDistance != null && prevDistance > 10f && dist > 10f) {
                  val ratio = dist / prevDistance
                  if (kotlin.math.abs(ratio - 1f) > 0.01f) {
                    onPinchZoom(ratio)
                  }
                }
                prevDistance = dist
                pressed.forEach { it.consume() }
              } else {
                prevDistance = null
              }
            }
          }
        }
  ) {
    Row(
      modifier = Modifier.fillMaxSize().verticalScroll(verticalScroll)
    ) {
      // Synchronized Left Line Number + Fold Gutter
      GutterColumn(
        gutterWidth = gutterWidth,
        visibleLogicalLines = visibleLogicalLines,
        lineStarts = lineStarts,
        activeLogicalLine = activeLogicalLine,
        foldStartMap = foldStartMap,
        foldedStartLines = foldedStartLines,
        errorLineNumbers = errorLineNumbers,
        textLayoutResult = textLayoutResult,
        visualTransformation = visualTransformation,
        rawText = value.text,
        fontFamily = fontFamily,
        fontSizeSp = fontSizeSp,
        onToggleFold = onToggleFold,
      )

      // Code Editor Surface
      val codeModifier =
        Modifier
          .weight(1f)
          .let { base -> if (wordWrap) base else base.horizontalScroll(horizontalScroll) }
          .drawBehind {
            val layout = textLayoutResult ?: return@drawBehind
            val maxLen = layout.layoutInput.text.length
            val mapping =
              visualTransformation.filter(androidx.compose.ui.text.AnnotatedString(value.text)).offsetMapping

            // Highlight active cursor line background
            val activeTrans = mapping.originalToTransformed(value.selection.start).coerceIn(0, maxLen)
            val activeVLine = layout.getLineForOffset(activeTrans)
            val top = layout.getLineTop(activeVLine)
            val bottom = layout.getLineBottom(activeVLine)
            drawRect(
              color = palette.activeLineBackground,
              topLeft = Offset(0f, top + 8.dp.toPx()),
              size = Size(size.width, bottom - top),
            )
          }
          .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 140.dp)

      Box(modifier = codeModifier) {
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          readOnly = isReadOnly,
          textStyle = textStyle,
          cursorBrush = SolidColor(palette.accent),
          visualTransformation = visualTransformation,
          onTextLayout = { textLayoutResult = it },
          modifier =
            Modifier
              .let { if (wordWrap) it.fillMaxWidth() else it.width(3000.dp) }
              .testTag("code_editor_input"),
        )
      }
    }

    // Floating Pinch-to-Zoom Badge
    AnimatedVisibility(
      visible = showZoomBadge,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.surface.copy(alpha = 0.92f),
        tonalElevation = 4.dp,
      ) {
        Text(
          text = "${fontSizeSp.roundToInt()} sp",
          color = palette.accent,
          fontSize = 12.sp,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
      }
    }
  }
}

@Composable
private fun GutterColumn(
  gutterWidth: androidx.compose.ui.unit.Dp,
  visibleLogicalLines: List<Int>,
  lineStarts: IntArray,
  activeLogicalLine: Int,
  foldStartMap: Map<Int, FoldBlock>,
  foldedStartLines: Set<Int>,
  errorLineNumbers: Set<Int>,
  textLayoutResult: TextLayoutResult?,
  visualTransformation: EditorVisualTransformation,
  rawText: String,
  fontFamily: FontFamily,
  fontSizeSp: Float,
  onToggleFold: (Int) -> Unit,
) {
  val palette = LocalEditorPalette.current
  val density = LocalDensity.current
  val topPaddingPx = with(density) { 8.dp.toPx() }
  val fallbackLineHeightPx = with(density) { (fontSizeSp * 1.48f).sp.toPx() }

  val mapping =
    remember(rawText, visualTransformation) {
      visualTransformation.filter(androidx.compose.ui.text.AnnotatedString(rawText)).offsetMapping
    }

  val totalContentHeightPx =
    textLayoutResult?.size?.height?.toFloat()?.plus(with(density) { 150.dp.toPx() })
      ?: ((visibleLogicalLines.size * fallbackLineHeightPx) + with(density) { 150.dp.toPx() })

  Layout(
    modifier =
      Modifier
        .width(gutterWidth)
        .background(palette.gutterBackground)
        .drawBehind {
          // Vertical divider line
          drawLine(
            color = palette.gutterText.copy(alpha = 0.18f),
            start = Offset(size.width - 1f, 0f),
            end = Offset(size.width - 1f, size.height),
            strokeWidth = 1f,
          )
        },
    content = {
      visibleLogicalLines.forEach { logicalLine ->
        val isActive = logicalLine == activeLogicalLine
        val hasError = logicalLine in errorLineNumbers
        val foldBlock = foldStartMap[logicalLine]
        val isFolded = logicalLine in foldedStartLines

        Row(
          modifier =
            Modifier
              .width(gutterWidth)
              .let {
                if (isActive) it.background(palette.activeLineBackground) else it
              }
              .let {
                if (foldBlock != null) it.clickable { onToggleFold(logicalLine) } else it
              }
              .padding(start = 4.dp, end = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = (logicalLine + 1).toString(),
            color =
              when {
                hasError -> Color(0xFFFF6B6B)
                isActive -> palette.accent
                else -> palette.gutterText
              },
            fontFamily = fontFamily,
            fontSize = (fontSizeSp * 0.85f).sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
          )
          if (foldBlock != null) {
            Icon(
              imageVector =
                if (isFolded) Icons.AutoMirrored.Filled.KeyboardArrowRight
                else Icons.Default.KeyboardArrowDown,
              contentDescription = "Toggle fold",
              tint = if (isFolded) palette.accent else palette.gutterText,
              modifier = Modifier.size(13.dp),
            )
          } else {
            Box(modifier = Modifier.width(13.dp))
          }
        }
      }
    },
  ) { measurables, constraints ->
    val layout = textLayoutResult
    val placeables =
      measurables.mapIndexed { idx, measurable ->
        val logicalLine = visibleLogicalLines[idx]
        val lineHeightPx =
          if (layout != null && logicalLine in lineStarts.indices) {
            val transOffset =
              mapping.originalToTransformed(lineStarts[logicalLine]).coerceIn(0, layout.layoutInput.text.length)
            val vLine = layout.getLineForOffset(transOffset)
            (layout.getLineBottom(vLine) - layout.getLineTop(vLine)).roundToInt().coerceAtLeast(1)
          } else {
            fallbackLineHeightPx.roundToInt().coerceAtLeast(1)
          }
        measurable.measure(
          constraints.copy(minHeight = lineHeightPx, maxHeight = lineHeightPx)
        )
      }

    val totalHeight = maxOf(totalContentHeightPx.roundToInt(), constraints.minHeight)
    layout(constraints.maxWidth, totalHeight) {
      placeables.forEachIndexed { idx, placeable ->
        val logicalLine = visibleLogicalLines[idx]
        val yPos =
          if (layout != null && logicalLine in lineStarts.indices) {
            val transOffset =
              mapping.originalToTransformed(lineStarts[logicalLine]).coerceIn(0, layout.layoutInput.text.length)
            val vLine = layout.getLineForOffset(transOffset)
            (topPaddingPx + layout.getLineTop(vLine)).roundToInt()
          } else {
            (topPaddingPx + idx * fallbackLineHeightPx).roundToInt()
          }
        placeable.placeRelative(0, yPos)
      }
    }
  }
}
