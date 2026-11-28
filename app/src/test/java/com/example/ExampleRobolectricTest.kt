package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.engine.CodeTransformEngine
import com.example.domain.model.IndentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `verify app metadata and version config`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("QuickEditor", appName)
    assertEquals("com.hangzai.quickeditor", BuildConfig.APPLICATION_ID)
    assertEquals("test", BuildConfig.VERSION_NAME)
    assertEquals(1, BuildConfig.VERSION_CODE)
  }

  @Test
  fun `json pretty print and minify work`() {
    val raw = """{"app":"QuickEditor","version":"test"}"""
    val pretty = CodeTransformEngine.formatJson(raw, IndentMode.SPACES_2, minify = false).getOrThrow()
    assertTrue(pretty.contains("\n  \"app\": \"QuickEditor\""))
    val minified = CodeTransformEngine.formatJson(pretty, IndentMode.SPACES_2, minify = true).getOrThrow()
    assertEquals(raw, minified)
  }
}
