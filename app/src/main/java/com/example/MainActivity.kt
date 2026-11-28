package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.EditorScreen
import com.example.ui.strings.LocalStrings
import com.example.ui.strings.stringsFor
import com.example.ui.theme.QuickEditorTheme
import com.example.ui.viewmodel.EditorViewModel

class MainActivity : ComponentActivity() {

  private val viewModel: EditorViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val isDark = uiState.activeTheme.isDark

      DisposableEffect(isDark) {
        enableEdgeToEdge(
          statusBarStyle =
            if (isDark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
          navigationBarStyle =
            if (isDark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        onDispose {}
      }

      val openDocumentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
          if (uri != null) {
            try {
              contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                  android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
              )
            } catch (_: SecurityException) {
              // Temporary permission still works for current session
            }
            viewModel.openSafDocument(uri)
          }
        }

      val createDocumentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
          if (uri != null) {
            viewModel.exportActiveTabToUri(uri)
          }
        }

      val openZipLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
          if (uri != null) {
            viewModel.openZipArchive(uri)
          }
        }

      val exportTabZipLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
          if (uri != null) {
            viewModel.exportActiveTabAsZip(uri)
          }
        }

      val exportWorkspaceZipLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
          if (uri != null) {
            viewModel.exportWorkspaceAsZip(uri)
          }
        }

      val exportHtmlLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
          if (uri != null) {
            viewModel.exportMarkdownAsHtmlToUri(uri)
          }
        }

      val exportPdfLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
          if (uri != null) {
            viewModel.exportMarkdownAsPdfToUri(uri)
          }
        }

      val strings = stringsFor(uiState.settings.appLanguage)

      CompositionLocalProvider(LocalStrings provides strings) {
        QuickEditorTheme(palette = uiState.activeTheme) {
          EditorScreen(
            viewModel = viewModel,
            onLaunchOpenDocument = { openDocumentLauncher.launch(arrayOf("text/*", "*/*")) },
            onLaunchCreateDocument = { suggested -> createDocumentLauncher.launch(suggested) },
            onLaunchOpenZip = { openZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
            onLaunchExportTabZip = { suggested -> exportTabZipLauncher.launch(suggested) },
            onLaunchExportWorkspaceZip = { exportWorkspaceZipLauncher.launch("quickeditor_workspace.zip") },
            onLaunchExportHtml = { suggested -> exportHtmlLauncher.launch(suggested) },
            onLaunchExportPdf = { suggested -> exportPdfLauncher.launch(suggested) },
          )
        }
      }
    }
  }

  override fun onPause() {
    super.onPause()
    viewModel.persistSessionNow()
  }

  override fun onStop() {
    super.onStop()
    viewModel.persistSessionNow()
  }
}
