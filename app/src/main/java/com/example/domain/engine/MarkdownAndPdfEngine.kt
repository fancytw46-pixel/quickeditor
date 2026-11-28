package com.example.domain.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.Html
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.webkit.WebView
import com.example.domain.model.CodeLanguage
import java.io.OutputStream

object MarkdownAndPdfEngine {

  fun buildHtmlPreviewDocument(
    title: String,
    content: String,
    language: CodeLanguage,
    isDark: Boolean,
  ): String {
    return when (language) {
      CodeLanguage.HTML -> content
      CodeLanguage.CSS ->
        """
        <!DOCTYPE html>
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1"/>
        <style>$content</style></head>
        <body>
          <div class="preview-container">
            <h1>CSS Live Preview</h1>
            <p>Sample paragraph styled by <strong>${escapeHtml(title)}</strong>.</p>
            <button>Action Button</button>
            <div class="card"><h2>Card Element</h2><p>Responsive layout block</p></div>
          </div>
        </body></html>
        """.trimIndent()
      CodeLanguage.JAVASCRIPT ->
        """
        <!DOCTYPE html>
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1"/>
        <style>
          body{font-family:sans-serif;padding:16px;background:${if (isDark) "#0f172a" else "#ffffff"};color:${if (isDark) "#e2e8f0" else "#0f172a"};}
          #output{padding:12px;border-radius:8px;background:${if (isDark) "#1e293b" else "#f1f5f9"};white-space:pre-wrap;font-family:monospace;}
        </style></head>
        <body>
          <h3>JS Live Output (${escapeHtml(title)})</h3>
          <div id="output">Running script...</div>
          <script>
            const outEl = document.getElementById('output');
            const origLog = console.log;
            const logs = [];
            console.log = function(...args) {
              logs.push(args.map(a => typeof a === 'object' ? JSON.stringify(a, null, 2) : String(a)).join(' '));
              outEl.textContent = logs.join('\n');
              origLog.apply(console, args);
            };
            try {
              $content
              if (logs.length === 0) outEl.textContent = 'Script executed with no console output.';
            } catch (err) {
              outEl.textContent = 'Error: ' + err.message;
              console.error(err.message);
            }
          </script>
        </body></html>
        """.trimIndent()
      else -> markdownToFullHtml(title, content, isDark)
    }
  }

  fun markdownToFullHtml(title: String, markdown: String, isDark: Boolean): String {
    val body = markdownToBodyHtml(markdown)
    val bg = if (isDark) "#0f172a" else "#ffffff"
    val fg = if (isDark) "#e2e8f0" else "#1e293b"
    val muted = if (isDark) "#94a3b8" else "#64748b"
    val codeBg = if (isDark) "#1e293b" else "#f1f5f9"
    val border = if (isDark) "#334155" else "#cbd5e1"
    val accent = if (isDark) "#38bdf8" else "#0284c7"

    return """
      <!DOCTYPE html>
      <html>
      <head>
        <meta charset="UTF-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
        <title>${escapeHtml(title)}</title>
        <style>
          body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; line-height: 1.65; margin: 0; padding: 20px; background: $bg; color: $fg; }
          h1, h2, h3, h4 { margin-top: 1.4em; margin-bottom: 0.5em; line-height: 1.25; }
          h1 { font-size: 1.85em; border-bottom: 1px solid $border; padding-bottom: 0.3em; }
          h2 { font-size: 1.45em; border-bottom: 1px solid $border; padding-bottom: 0.25em; }
          a { color: $accent; text-decoration: none; }
          code { background: $codeBg; padding: 2px 6px; border-radius: 4px; font-family: monospace; font-size: 0.92em; }
          pre { background: $codeBg; padding: 14px; border-radius: 8px; overflow-x: auto; border: 1px solid $border; }
          pre code { background: transparent; padding: 0; }
          blockquote { border-left: 4px solid $accent; margin: 1em 0; padding: 0.2em 1em; color: $muted; }
          table { border-collapse: collapse; width: 100%; margin: 1em 0; }
          th, td { border: 1px solid $border; padding: 8px 12px; text-align: left; }
          th { background: $codeBg; }
          hr { border: none; border-top: 1px solid $border; margin: 1.5em 0; }
          ul, ol { padding-left: 1.5em; }
          input[type="checkbox"] { margin-right: 6px; }
        </style>
      </head>
      <body>
        $body
      </body>
      </html>
    """.trimIndent()
  }

  fun markdownToBodyHtml(markdown: String): String {
    val lines = markdown.replace("\r\n", "\n").split("\n")
    val sb = StringBuilder()
    var i = 0
    var inUl = false
    var inOl = false

    fun closeLists() {
      if (inUl) {
        sb.append("</ul>\n")
        inUl = false
      }
      if (inOl) {
        sb.append("</ol>\n")
        inOl = false
      }
    }

    while (i < lines.size) {
      val raw = lines[i]
      val trimmed = raw.trim()

      // Fenced code block
      if (trimmed.startsWith("```")) {
        closeLists()
        val lang = trimmed.removePrefix("```").trim()
        val codeLines = mutableListOf<String>()
        i++
        while (i < lines.size && !lines[i].trim().startsWith("```")) {
          codeLines.add(lines[i])
          i++
        }
        sb.append("<pre><code class=\"language-${escapeHtml(lang)}\">")
        sb.append(escapeHtml(codeLines.joinToString("\n")))
        sb.append("</code></pre>\n")
        i++
        continue
      }

      if (trimmed.isEmpty()) {
        closeLists()
        i++
        continue
      }

      // Horizontal rule
      if (trimmed.matches(Regex("^(-{3,}|\\*{3,}|_{3,})$"))) {
        closeLists()
        sb.append("<hr />\n")
        i++
        continue
      }

      // Headings
      val headingMatch = Regex("^(#{1,6})\\s+(.+)$").find(trimmed)
      if (headingMatch != null) {
        closeLists()
        val level = headingMatch.groupValues[1].length
        val content = renderInlineMarkdown(headingMatch.groupValues[2])
        sb.append("<h$level>$content</h$level>\n")
        i++
        continue
      }

      // Blockquote
      if (trimmed.startsWith(">")) {
        closeLists()
        val quoteText = renderInlineMarkdown(trimmed.removePrefix(">").trim())
        sb.append("<blockquote><p>$quoteText</p></blockquote>\n")
        i++
        continue
      }

      // Markdown table
      if (trimmed.startsWith("|") && i + 1 < lines.size && lines[i + 1].trim().matches(Regex("^\\|[\\s:|-]+\\|?$"))) {
        closeLists()
        val headers = splitTableRow(trimmed)
        sb.append("<table><thead><tr>")
        headers.forEach { sb.append("<th>${renderInlineMarkdown(it)}</th>") }
        sb.append("</tr></thead><tbody>\n")
        i += 2
        while (i < lines.size && lines[i].trim().startsWith("|")) {
          val cells = splitTableRow(lines[i].trim())
          sb.append("<tr>")
          cells.forEach { sb.append("<td>${renderInlineMarkdown(it)}</td>") }
          sb.append("</tr>\n")
          i++
        }
        sb.append("</tbody></table>\n")
        continue
      }

      // Unordered / Task list
      val ulMatch = Regex("^[-*+]\\s+(.+)$").find(trimmed)
      if (ulMatch != null) {
        if (inOl) {
          sb.append("</ol>\n")
          inOl = false
        }
        if (!inUl) {
          sb.append("<ul>\n")
          inUl = true
        }
        val item = ulMatch.groupValues[1]
        val taskMatch = Regex("^\\[([ xX])]\\s*(.*)$").find(item)
        if (taskMatch != null) {
          val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
          val checkedAttr = if (checked) "checked" else ""
          sb.append("<li><input type=\"checkbox\" disabled $checkedAttr />${renderInlineMarkdown(taskMatch.groupValues[2])}</li>\n")
        } else {
          sb.append("<li>${renderInlineMarkdown(item)}</li>\n")
        }
        i++
        continue
      }

      // Ordered list
      val olMatch = Regex("^\\d+\\.\\s+(.+)$").find(trimmed)
      if (olMatch != null) {
        if (inUl) {
          sb.append("</ul>\n")
          inUl = false
        }
        if (!inOl) {
          sb.append("<ol>\n")
          inOl = true
        }
        sb.append("<li>${renderInlineMarkdown(olMatch.groupValues[1])}</li>\n")
        i++
        continue
      }

      closeLists()
      sb.append("<p>${renderInlineMarkdown(trimmed)}</p>\n")
      i++
    }

    closeLists()
    return sb.toString()
  }

  private fun splitTableRow(row: String): List<String> {
    return row.trim().trim('|').split('|').map { it.trim() }
  }

  private fun renderInlineMarkdown(text: String): String {
    var out = escapeHtml(text)
    out = out.replace(Regex("`([^`]+)`")) { "<code>${it.groupValues[1]}</code>" }
    out = out.replace(Regex("\\*\\*([^*]+)\\*\\*")) { "<strong>${it.groupValues[1]}</strong>" }
    out = out.replace(Regex("~~([^~]+)~~")) { "<del>${it.groupValues[1]}</del>" }
    out = out.replace(Regex("\\*([^*]+)\\*")) { "<em>${it.groupValues[1]}</em>" }
    out = out.replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)")) {
      "<a href=\"${it.groupValues[2]}\">${it.groupValues[1]}</a>"
    }
    return out
  }

  fun escapeHtml(text: String): String {
    return text
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
  }

  /**
   * Generates a multi-page A4 PDF directly to an OutputStream from rendered Markdown/Text.
   */
  fun writeMarkdownPdfToStream(title: String, markdown: String, outputStream: OutputStream) {
    val htmlBody = markdownToBodyHtml(markdown)
    val spanned = Html.fromHtml(htmlBody, Html.FROM_HTML_MODE_COMPACT)

    val pageWidth = 595 // A4 72dpi
    val pageHeight = 842
    val margin = 42
    val contentWidth = pageWidth - margin * 2

    val titlePaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val bodyPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val footerPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 9f
      }

    val staticLayout =
      StaticLayout.Builder.obtain(spanned, 0, spanned.length, bodyPaint, contentWidth)
        .setLineSpacing(4f, 1.15f)
        .build()

    val pdf = PdfDocument()
    try {
      var pageNumber = 1
      var currentLine = 0
      val totalLines = staticLayout.lineCount

      while (currentLine < totalLines || pageNumber == 1) {
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        val page = pdf.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        var topOffset = margin.toFloat()

        if (pageNumber == 1) {
          canvas.drawText(title, margin.toFloat(), topOffset + 14f, titlePaint)
          topOffset += 34f
        }

        val maxContentBottom = pageHeight - margin - 24f
        val startY = if (currentLine < totalLines) staticLayout.getLineTop(currentLine) else 0
        var lastFittingLine = currentLine
        while (lastFittingLine < totalLines) {
          val lineBottom = staticLayout.getLineBottom(lastFittingLine) - startY
          if (topOffset + lineBottom > maxContentBottom && lastFittingLine > currentLine) break
          lastFittingLine++
        }

        if (currentLine < totalLines) {
          canvas.save()
          canvas.translate(margin.toFloat(), topOffset - startY)
          canvas.clipRect(0f, startY.toFloat(), contentWidth.toFloat(), (staticLayout.getLineBottom(lastFittingLine - 1)).toFloat())
          staticLayout.draw(canvas)
          canvas.restore()
        }

        canvas.drawText(
          "QuickEditor • Page $pageNumber",
          margin.toFloat(),
          (pageHeight - 20).toFloat(),
          footerPaint,
        )
        pdf.finishPage(page)

        currentLine = lastFittingLine
        pageNumber++
        if (currentLine >= totalLines) break
      }
      pdf.writeTo(outputStream)
    } finally {
      pdf.close()
    }
  }

  fun printWebViewAsPdf(context: Context, webView: WebView, jobName: String) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val adapter = webView.createPrintDocumentAdapter(jobName)
    printManager.print(jobName, adapter, PrintAttributes.Builder().build())
  }
}
