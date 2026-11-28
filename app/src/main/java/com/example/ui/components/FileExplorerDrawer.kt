package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.local.FileHistoryEntity
import com.example.domain.model.WorkspaceEntry
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.LocalEditorPalette
import com.example.ui.viewmodel.ExplorerSection

@Composable
fun FileExplorerDrawer(
  section: ExplorerSection,
  currentFolder: String,
  workspaceEntries: List<WorkspaceEntry>,
  recentFiles: List<FileHistoryEntity>,
  starredFiles: List<FileHistoryEntity>,
  trashEntries: List<WorkspaceEntry>,
  onSelectSection: (ExplorerSection) -> Unit,
  onNavigateUp: () -> Unit,
  onOpenFolder: (String) -> Unit,
  onOpenFile: (String) -> Unit,
  onOpenRecent: (FileHistoryEntity) -> Unit,
  onCreateFile: (String) -> Unit,
  onCreateFolder: (String) -> Unit,
  onImportFromDevice: () -> Unit,
  onBrowseZip: () -> Unit,
  onExportCurrentZip: () -> Unit,
  onExportWorkspaceZip: () -> Unit,
  onRenameEntry: (String, String) -> Unit,
  onDuplicateEntry: (String) -> Unit,
  onToggleStar: (path: String, name: String, safUri: String?) -> Unit,
  onMoveToTrash: (String) -> Unit,
  onRestoreTrash: (String) -> Unit,
  onDeleteTrashPermanently: (String) -> Unit,
  onEmptyTrash: () -> Unit,
  onClearRecent: () -> Unit,
  onOpenAbout: () -> Unit,
  onCloseDrawer: () -> Unit,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current

  var showNewFileDialog by remember { mutableStateOf(false) }
  var showNewFolderDialog by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<WorkspaceEntry?>(null) }

  ModalDrawerSheet(
    drawerContainerColor = palette.surface,
    drawerContentColor = palette.textPrimary,
    modifier = Modifier.width(316.dp),
  ) {
    Column(modifier = Modifier.fillMaxHeight()) {
      // Header
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(palette.background)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = strings.appName,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
          )
          Text(
            text = "${strings.versionLabel}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            color = palette.accent,
            fontSize = 11.5.sp,
            modifier = Modifier.clickable { onOpenAbout() }.testTag("drawer_version_label"),
          )
        }

        Row {
          IconButton(onClick = onImportFromDevice, modifier = Modifier.testTag("import_file_btn")) {
            Icon(
              Icons.Default.FolderOpen,
              contentDescription = strings.importDeviceFile,
              tint = palette.accent,
            )
          }
          IconButton(onClick = onBrowseZip, modifier = Modifier.testTag("browse_zip_btn")) {
            Icon(
              Icons.Default.Archive,
              contentDescription = strings.openZip,
              tint = palette.typeColor,
            )
          }
        }
      }

      // Section Switcher
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        SectionTab(
          label = strings.files,
          selected = section == ExplorerSection.FILES,
          onClick = { onSelectSection(ExplorerSection.FILES) },
          modifier = Modifier.weight(1f).testTag("explorer_tab_files"),
        )
        SectionTab(
          label = strings.recent,
          selected = section == ExplorerSection.RECENT,
          onClick = { onSelectSection(ExplorerSection.RECENT) },
          modifier = Modifier.weight(1f).testTag("explorer_tab_recent"),
        )
        SectionTab(
          label = strings.starred,
          selected = section == ExplorerSection.STARRED,
          onClick = { onSelectSection(ExplorerSection.STARRED) },
          modifier = Modifier.weight(1f).testTag("explorer_tab_starred"),
        )
        SectionTab(
          label = strings.trash,
          selected = section == ExplorerSection.TRASH,
          onClick = { onSelectSection(ExplorerSection.TRASH) },
          modifier = Modifier.weight(1f).testTag("explorer_tab_trash"),
        )
      }

      HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f))

      // Toolbar for active section
      when (section) {
        ExplorerSection.FILES -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (currentFolder.isNotEmpty()) {
              IconButton(onClick = onNavigateUp, modifier = Modifier.size(32.dp)) {
                Icon(
                  Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = strings.upOneFolder,
                  tint = palette.textPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Text(
              text = if (currentFolder.isEmpty()) "/${strings.allFilesFilter}" else "/$currentFolder",
              color = palette.textSecondary,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = { showNewFileDialog = true },
              modifier = Modifier.size(34.dp).testTag("new_workspace_file_btn"),
            ) {
              Icon(
                Icons.Default.NoteAdd,
                contentDescription = strings.newFile,
                tint = palette.accent,
                modifier = Modifier.size(19.dp),
              )
            }
            IconButton(
              onClick = { showNewFolderDialog = true },
              modifier = Modifier.size(34.dp).testTag("new_workspace_folder_btn"),
            ) {
              Icon(
                Icons.Default.CreateNewFolder,
                contentDescription = strings.newFolder,
                tint = palette.textPrimary,
                modifier = Modifier.size(19.dp),
              )
            }
          }
        }
        ExplorerSection.RECENT -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(onClick = onClearRecent) {
              Text(strings.clearHistory, fontSize = 12.sp, color = palette.textSecondary)
            }
          }
        }
        ExplorerSection.TRASH -> {
          if (trashEntries.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.End,
            ) {
              TextButton(onClick = onEmptyTrash) {
                Text(strings.emptyTrash, fontSize = 12.sp, color = palette.keywordColor)
              }
            }
          }
        }
        ExplorerSection.STARRED -> Unit
      }

      // Main List
      LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (section) {
          ExplorerSection.FILES -> {
            if (workspaceEntries.isEmpty()) {
              item { EmptyExplorerMessage(strings.emptyFolder) }
            } else {
              items(workspaceEntries, key = { it.absolutePath }) { entry ->
                WorkspaceFileRow(
                  entry = entry,
                  onClick = {
                    if (entry.isDirectory) {
                      onOpenFolder(entry.relativePath)
                    } else {
                      onOpenFile(entry.absolutePath)
                      onCloseDrawer()
                    }
                  },
                  onRename = { renameTarget = entry },
                  onDuplicate = { onDuplicateEntry(entry.absolutePath) },
                  onToggleStar = { onToggleStar(entry.absolutePath, entry.name, null) },
                  onMoveToTrash = { onMoveToTrash(entry.absolutePath) },
                )
              }
            }
          }
          ExplorerSection.RECENT -> {
            if (recentFiles.isEmpty()) {
              item { EmptyExplorerMessage(strings.emptyRecent) }
            } else {
              items(recentFiles, key = { it.path }) { item ->
                HistoryFileRow(
                  item = item,
                  onClick = {
                    onOpenRecent(item)
                    onCloseDrawer()
                  },
                  onToggleStar = { onToggleStar(item.path, item.name, item.safUri) },
                )
              }
            }
          }
          ExplorerSection.STARRED -> {
            if (starredFiles.isEmpty()) {
              item { EmptyExplorerMessage(strings.emptyStarred) }
            } else {
              items(starredFiles, key = { it.path }) { item ->
                HistoryFileRow(
                  item = item,
                  onClick = {
                    onOpenRecent(item)
                    onCloseDrawer()
                  },
                  onToggleStar = { onToggleStar(item.path, item.name, item.safUri) },
                )
              }
            }
          }
          ExplorerSection.TRASH -> {
            if (trashEntries.isEmpty()) {
              item { EmptyExplorerMessage(strings.emptyTrashMsg) }
            } else {
              items(trashEntries, key = { it.absolutePath }) { entry ->
                TrashFileRow(
                  entry = entry,
                  onRestore = { onRestoreTrash(entry.absolutePath) },
                  onDeleteForever = { onDeleteTrashPermanently(entry.absolutePath) },
                )
              }
            }
          }
        }
      }

      // Footer ZIP Export Actions
      HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f))
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TextButton(
          onClick = {
            onExportCurrentZip()
            onCloseDrawer()
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.exportCurrentZip, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(
          onClick = {
            onExportWorkspaceZip()
            onCloseDrawer()
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.exportWorkspaceZip, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }

  if (showNewFileDialog) {
    SingleInputDialog(
      title = strings.newFile,
      placeholder = "script.kt",
      initialValue = "",
      onDismiss = { showNewFileDialog = false },
      onConfirm = { name ->
        showNewFileDialog = false
        onCreateFile(name)
        onCloseDrawer()
      },
    )
  }

  if (showNewFolderDialog) {
    SingleInputDialog(
      title = strings.newFolder,
      placeholder = "src",
      initialValue = "",
      onDismiss = { showNewFolderDialog = false },
      onConfirm = { name ->
        showNewFolderDialog = false
        onCreateFolder(name)
      },
    )
  }

  renameTarget?.let { target ->
    SingleInputDialog(
      title = strings.rename,
      placeholder = strings.enterName,
      initialValue = target.name,
      onDismiss = { renameTarget = null },
      onConfirm = { newName ->
        renameTarget = null
        onRenameEntry(target.absolutePath, newName)
      },
    )
  }
}

@Composable
private fun SectionTab(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceVariant)
        .clickable(onClick = onClick)
        .padding(vertical = 7.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      fontSize = 11.5.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = if (selected) palette.accent else palette.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun WorkspaceFileRow(
  entry: WorkspaceEntry,
  onClick: () -> Unit,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onToggleStar: () -> Unit,
  onMoveToTrash: () -> Unit,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  var menuOpen by remember { mutableStateOf(false) }

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
      contentDescription = null,
      tint = if (entry.isDirectory) palette.operatorColor else palette.accent,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = entry.name,
        color = palette.textPrimary,
        fontSize = 13.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!entry.isDirectory) {
        Text(
          text = "${entry.sizeBytes} B",
          color = palette.textSecondary,
          fontSize = 11.sp,
        )
      }
    }
    if (!entry.isDirectory) {
      IconButton(onClick = onToggleStar, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = if (entry.isStarred) Icons.Default.Star else Icons.Default.StarOutline,
          contentDescription = strings.star,
          tint = if (entry.isStarred) palette.operatorColor else palette.textSecondary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
    Box {
      IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
        Icon(
          Icons.Default.MoreVert,
          contentDescription = "Options",
          tint = palette.textSecondary,
          modifier = Modifier.size(18.dp),
        )
      }
      DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
        DropdownMenuItem(
          text = { Text(strings.rename) },
          onClick = {
            menuOpen = false
            onRename()
          },
        )
        if (!entry.isDirectory) {
          DropdownMenuItem(
            text = { Text(strings.duplicateFile) },
            onClick = {
              menuOpen = false
              onDuplicate()
            },
          )
        }
        DropdownMenuItem(
          text = { Text(strings.moveToTrash) },
          onClick = {
            menuOpen = false
            onMoveToTrash()
          },
        )
      }
    }
  }
}

@Composable
private fun HistoryFileRow(
  item: FileHistoryEntity,
  onClick: () -> Unit,
  onToggleStar: () -> Unit,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(start = 14.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (item.isStarred) Icons.Default.Star else Icons.Default.History,
      contentDescription = null,
      tint = if (item.isStarred) palette.operatorColor else palette.accent,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = item.name,
        color = palette.textPrimary,
        fontSize = 13.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = item.path,
        color = palette.textSecondary,
        fontSize = 10.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    IconButton(onClick = onToggleStar, modifier = Modifier.size(34.dp)) {
      Icon(
        imageVector = if (item.isStarred) Icons.Default.Star else Icons.Default.StarOutline,
        contentDescription = strings.star,
        tint = if (item.isStarred) palette.operatorColor else palette.textSecondary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun TrashFileRow(
  entry: WorkspaceEntry,
  onRestore: () -> Unit,
  onDeleteForever: () -> Unit,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Default.Delete,
      contentDescription = null,
      tint = palette.textSecondary,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.width(10.dp))
    Text(
      text = entry.name,
      color = palette.textPrimary,
      fontSize = 13.5.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    IconButton(onClick = onRestore, modifier = Modifier.size(34.dp)) {
      Icon(
        Icons.Default.RestoreFromTrash,
        contentDescription = strings.restore,
        tint = palette.accent,
        modifier = Modifier.size(19.dp),
      )
    }
    IconButton(onClick = onDeleteForever, modifier = Modifier.size(34.dp)) {
      Icon(
        Icons.Default.DeleteForever,
        contentDescription = strings.deletePermanently,
        tint = palette.keywordColor,
        modifier = Modifier.size(19.dp),
      )
    }
  }
}

@Composable
private fun EmptyExplorerMessage(text: String) {
  val palette = LocalEditorPalette.current
  Column(
    modifier = Modifier.fillMaxWidth().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      Icons.Default.Description,
      contentDescription = null,
      tint = palette.gutterText,
      modifier = Modifier.size(34.dp),
    )
    Spacer(Modifier.height(8.dp))
    Text(text = text, color = palette.textSecondary, fontSize = 13.sp)
  }
}

@Composable
fun SingleInputDialog(
  title: String,
  placeholder: String,
  initialValue: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  val strings = LocalStrings.current
  var text by remember(initialValue) { mutableStateOf(initialValue) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = true,
        label = { Text(placeholder) },
        modifier = Modifier.fillMaxWidth().testTag("single_input_field"),
      )
    },
    confirmButton = {
      Button(
        onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
        modifier = Modifier.testTag("single_input_confirm"),
      ) {
        Text(strings.confirm)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(strings.cancel)
      }
    },
  )
}
