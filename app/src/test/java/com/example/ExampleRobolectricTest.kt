package com.example

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.StarterSamples
import com.example.engine.CleanCodeAnalyzer
import com.example.engine.Language
import com.example.ui.IdeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("LintCraft", appName)
  }

  @Test
  fun `instantiate IdeViewModel and MainActivity and analyze starter files`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = ViewModelProvider.AndroidViewModelFactory.getInstance(app).create(IdeViewModel::class.java)
    assertNotNull(vm)
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    assertNotNull(controller.get())
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    for (sample in StarterSamples.defaultFiles()) {
      val lang = Language.fromFileName(sample.name)
      val res = CleanCodeAnalyzer.analyze(sample.content, lang)
      assertTrue(res.diagnostics.isNotEmpty())
    }
  }
}
