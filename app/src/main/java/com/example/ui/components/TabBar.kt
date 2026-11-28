package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.domain.model.EditorTab
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.LocalEditorPalette

@Composable
fun TabBar(
  tabs: List<EditorTab>,
  activeTabId: String?,
  onSelectTab: (String) -> Unit,
  onCloseTab: (String) -> Unit,
  onNewTab: () -> Unit,
  onMoveTab: (Int, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  val scrollState = rememberScrollState()

  var draggedIndex by remember { mutableIntStateOf(-1) }
  var dragOffsetX by remember { mutableFloatStateOf(0f) }
  val tabBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.surface)
        .padding(horizontal = 6.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f).horizontalScroll(scrollState),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      tabs.forEachIndexed { index, tab ->
        val isActive = tab.id == activeTabId
        val isDragging = draggedIndex == index
        val bgColor = if (isActive) palette.background else palette.surfaceVariant.copy(alpha = 0.65f)
        val borderColor =
          if (isActive) palette.accent.copy(alpha = 0.7f) else palette.gutterText.copy(alpha = 0.18f)

        Row(
          modifier =
            Modifier
              .zIndex(if (isDragging) 2f else 0f)
              .graphicsLayer {
                translationX = if (isDragging) dragOffsetX else 0f
                scaleX = if (isDragging) 1.03f else 1f
                scaleY = if (isDragging) 1.03f else 1f
              }
              .onGloballyPositioned { coords ->
                val x = coords.positionInParent().x
                tabBounds[index] = x to (x + coords.size.width)
              }
              .pointerInput(tabs.size, index) {
                detectDragGesturesAfterLongPress(
                  onDragStart = {
                    draggedIndex = index
                    dragOffsetX = 0f
                  },
                  onDragEnd = {
                    draggedIndex = -1
                    dragOffsetX = 0f
                  },
                  onDragCancel = {
                    draggedIndex = -1
                    dragOffsetX = 0f
                  },
                  onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetX += dragAmount.x
                    val curIdx = draggedIndex
                    val bounds = tabBounds[curIdx] ?: return@detectDragGesturesAfterLongPress
                    val center = (bounds.first + bounds.second) / 2f + dragOffsetX
                    if (curIdx > 0) {
                      val prev = tabBounds[curIdx - 1]
                      if (prev != null && center < (prev.first + prev.second) / 2f) {
                        onMoveTab(curIdx, curIdx - 1)
                        draggedIndex = curIdx - 1
                        dragOffsetX = 0f
                        return@detectDragGesturesAfterLongPress
                      }
                    }
                    if (curIdx < tabs.lastIndex) {
                      val next = tabBounds[curIdx + 1]
                      if (next != null && center > (next.first + next.second) / 2f) {
                        onMoveTab(curIdx, curIdx + 1)
                        draggedIndex = curIdx + 1
                        dragOffsetX = 0f
                      }
                    }
                  },
                )
              }
              .clip(RoundedCornerShape(10.dp))
              .background(bgColor)
              .border(1.dp, borderColor, RoundedCornerShape(10.dp))
              .clickable { onSelectTab(tab.id) }
              .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
              .testTag("editor_tab_$index"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (tab.isReadOnly) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = strings.statusReadOnly,
              tint = palette.operatorColor,
              modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
          }

          Text(
            text = tab.title,
            color = if (isActive) palette.textPrimary else palette.textSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 4.dp),
          )

          if (tab.isDirty) {
            Box(
              modifier =
                Modifier
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(palette.accent)
            )
            Spacer(Modifier.width(4.dp))
          }

          Box(
            modifier =
              Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable { onCloseTab(tab.id) }
                .testTag("close_tab_$index"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = strings.close,
              tint = palette.textSecondary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }

    Spacer(Modifier.width(4.dp))
    IconButton(
      onClick = onNewTab,
      modifier = Modifier.minimumInteractiveComponentSize().size(38.dp).testTag("new_tab_button"),
    ) {
      Icon(
        imageVector = Icons.Default.Add,
        contentDescription = strings.newTab,
        tint = MaterialTheme.colorScheme.primary,
      )
    }
  }
}
