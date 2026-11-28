package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.engine.MarkdownAndPdfEngine
import com.example.domain.model.CodeLanguage
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalEditorPalette

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivePreviewModal(
  title: String,
  content: String,
  language: CodeLanguage,
  isDarkTheme: Boolean,
  onExportHtml: () -> Unit,
  onExportPdf: () -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)

  val context = LocalContext.current
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current

  val isMarkdown = language != CodeLanguage.HTML &&
    language != CodeLanguage.CSS &&
    language != CodeLanguage.JAVASCRIPT

  var desktopMode by remember { mutableStateOf(false) }
  var showConsole by remember { mutableStateOf(false) }
  var reloadTick by remember { mutableIntStateOf(0) }
  val consoleLogs = remember { mutableStateListOf<String>() }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  val htmlPayload =
    remember(title, content, language, isDarkTheme, reloadTick) {
      MarkdownAndPdfEngine.buildHtmlPreviewDocument(
        title = title,
        content = content,
        language = language,
        isDark = isDarkTheme,
      )
    }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = palette.background,
  ) {
    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text(
                text = if (isMarkdown) strings.liveMarkdownPreview else strings.liveHtmlPreview,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
              )
              Text(text = title, fontSize = 11.5.sp, color = palette.textSecondary)
            }
          },
          navigationIcon = {
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("preview_back_btn")) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
            }
          },
          actions = {
            if (!isMarkdown) {
              IconButton(onClick = { showConsole = !showConsole }) {
                Icon(
                  Icons.Default.Terminal,
                  contentDescription = strings.consoleOutput,
                  tint = if (showConsole) palette.accent else palette.textSecondary,
                )
              }
              IconButton(onClick = { desktopMode = !desktopMode }) {
                Icon(
                  if (desktopMode) Icons.Default.PhoneAndroid else Icons.Default.DesktopWindows,
                  contentDescription = if (desktopMode) strings.mobileMode else strings.desktopMode,
                )
              }
            } else {
              IconButton(onClick = onExportHtml, modifier = Modifier.testTag("export_html_btn")) {
                Icon(Icons.Default.Code, contentDescription = strings.exportHtml)
              }
              IconButton(onClick = onExportPdf, modifier = Modifier.testTag("export_pdf_btn")) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = strings.exportPdf)
              }
              IconButton(
                onClick = {
                  webViewRef?.let {
                    MarkdownAndPdfEngine.printWebViewAsPdf(context, it, title)
                  }
                },
                modifier = Modifier.testTag("print_pdf_btn"),
              ) {
                Icon(Icons.Default.Print, contentDescription = strings.printPdf)
              }
            }
            IconButton(onClick = { reloadTick++ }) {
              Icon(Icons.Default.Refresh, contentDescription = strings.reload)
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = palette.surface,
              titleContentColor = palette.textPrimary,
            ),
        )
      },
      containerColor = palette.background,
    ) { innerPadding ->
      Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (isMarkdown) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = false,
              onClick = onExportHtml,
              label = { Text(strings.exportHtml, fontSize = 12.sp) },
              leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
            )
            FilterChip(
              selected = false,
              onClick = onExportPdf,
              label = { Text(strings.exportPdf, fontSize = 12.sp) },
              leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
            )
          }
          HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f))
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          AndroidView(
            factory = { ctx ->
              WebView(ctx).apply {
                settings.javaScriptEnabled = !isMarkdown
                settings.domStorageEnabled = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = WebViewClient()
                webChromeClient =
                  object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                      consoleMessage?.let {
                        consoleLogs.add("[${it.messageLevel()}] ${it.message()}")
                      }
                      return true
                    }
                  }
                webViewRef = this
              }
            },
            update = { webView ->
              webView.settings.useWideViewPort = desktopMode
              webView.settings.loadWithOverviewMode = desktopMode
              webView.loadDataWithBaseURL(null, htmlPayload, "text/html", "UTF-8", null)
            },
            modifier = Modifier.fillMaxSize().testTag("live_preview_webview"),
          )
        }

        if (showConsole && !isMarkdown) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(palette.surface)
                .border(0.5.dp, palette.gutterText.copy(alpha = 0.3f))
                .padding(8.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.consoleOutput,
                color = palette.accent,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
              )
              Text(
                text = "(${consoleLogs.size})",
                color = palette.textSecondary,
                fontSize = 11.sp,
              )
            }
            Spacer(Modifier.height(4.dp))
            LazyColumn(modifier = Modifier.fillMaxSize()) {
              items(consoleLogs) { logLine ->
                Text(
                  text = logLine,
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 11.5.sp,
                  color = palette.textPrimary,
                  modifier = Modifier.padding(vertical = 2.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
