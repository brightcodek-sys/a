package com.example

import com.example.engine.CleanCodeAnalyzer
import com.example.engine.ImportOrganizer
import com.example.engine.Language
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanCodeAnalyzerTest {

  @Test
  fun vueSfcAnalyzer_keepsTemplateUsedImportsAndFixesScriptAndCss() {
    val input = """
      <script setup>
      import { unusedFn } from './dead';
      import UserBadge from './components/UserBadge.vue';
      import { ref } from 'vue';
      import './theme.css';

      var label = 'Ready';
      const count = ref(0);
      </script>

      <template>
        <UserBadge :title="label" />
        <li v-for="item in items">{{ item }}</li>
      </template>

      <style scoped>
      .box {
        margin: 0px;
        color: #ffffff !important;
      }
      </style>
    """.trimIndent()

    val result = CleanCodeAnalyzer.analyze(input, Language.VUE)
    assertTrue(result.diagnostics.any { it.ruleId == "UNUSED_IMPORT" && it.snippet.contains("unusedFn") })
    assertTrue(result.diagnostics.any { it.ruleId == "NO_VAR" })
    assertTrue(result.diagnostics.any { it.ruleId == "VUE_REQUIRE_V_FOR_KEY" })
    assertTrue(result.diagnostics.any { it.ruleId == "LENGTH_ZERO_NO_UNIT" })
    assertTrue(result.diagnostics.any { it.ruleId == "NO_IMPORTANT" })

    val fixed = CleanCodeAnalyzer.fixAllSafeIssues(input, Language.VUE)
    assertFalse(fixed.contains("unusedFn"))
    assertTrue(fixed.contains("UserBadge"))
    assertTrue(fixed.contains("const label = 'Ready';"))
    assertTrue(fixed.contains("margin: 0;"))
    assertTrue(fixed.contains("color: #fff;"))

    // vue external import before relative component import before css import
    val vueIdx = fixed.indexOf("import { ref } from 'vue';")
    val compIdx = fixed.indexOf("import UserBadge from './components/UserBadge.vue';")
    val cssIdx = fixed.indexOf("import './theme.css';")
    assertTrue(vueIdx in 0 until compIdx && compIdx < cssIdx)
  }

  @Test
  fun htmlAnalyzer_checksAccessibilitySecurityAndSortsHeadTags() {
    val input = """
      <!DOCTYPE html>
      <html>
      <head>
        <script src="/app.js"></script>
        <link rel="stylesheet" href="/b.css">
        <link rel="stylesheet" href="/a.css">
        <link rel="stylesheet" href="/a.css">
      </head>
      <body>
        <img src="/hero.png">
        <a href="https://example.com" target="_blank">Visit</a>
        <button>Click</button>
      </body>
      </html>
    """.trimIndent()

    val result = CleanCodeAnalyzer.analyze(input, Language.HTML)
    assertTrue(result.diagnostics.any { it.ruleId == "A11Y_IMG_ALT" })
    assertTrue(result.diagnostics.any { it.ruleId == "SEC_NOOPENER" })
    assertTrue(result.diagnostics.any { it.ruleId == "HTML_BUTTON_TYPE" })
    assertTrue(result.diagnostics.any { it.ruleId == "DUPLICATE_IMPORT" })

    val fixed = CleanCodeAnalyzer.fixAllSafeIssues(input, Language.HTML)
    assertTrue(fixed.contains("alt=\"\""))
    assertTrue(fixed.contains("rel=\"noopener noreferrer\""))
    assertTrue(fixed.contains("type=\"button\""))
    assertTrue(fixed.indexOf("/a.css") < fixed.indexOf("/b.css"))
    assertTrue(fixed.indexOf("/b.css") < fixed.indexOf("/app.js"))
  }

  @Test
  fun jsAnalyzer_mergesImportsFixesVarLetAndTemplateLiterals() {
    val input = """
      import { b } from './mod';
      import { unused } from './dead';
      import { a } from './mod';

      export function check(name, x) {
        var greeting = 'Hello ' + name;
        let limit = 10;
        const valA = a(limit);
        const valB = b(x);
        if (valA == valB) {
          return true;
        } else {
          return false;
        }
      }
    """.trimIndent()

    val fixed = CleanCodeAnalyzer.fixAllSafeIssues(input, Language.JAVASCRIPT)
    assertTrue(fixed.contains("import { a, b } from './mod';"))
    assertFalse(fixed.contains("unused"))
    assertTrue(fixed.contains("const greeting = `Hello \${name}`;"))
    assertTrue(fixed.contains("const limit = 10;"))
    assertTrue(fixed.contains("return valA === valB;"))
  }

  @Test
  fun cssAndJsonAnalyzers_detectAndFixIssues() {
    val css = """
      @import './local.css';
      @import 'https://cdn.example.com/reset.css';
      @import './local.css';
      .btn { padding: 0rem; color: #aabbcc !important; }
    """.trimIndent()
    val fixedCss = CleanCodeAnalyzer.fixAllSafeIssues(css, Language.CSS)
    assertTrue(fixedCss.indexOf("https://cdn.example.com/reset.css") < fixedCss.indexOf("./local.css"))
    assertTrue(fixedCss.contains("padding: 0;"))
    assertTrue(fixedCss.contains("color: #abc;"))

    val json = """
      {
        'name': 'demo',
      }
    """.trimIndent()
    val fixedJson = CleanCodeAnalyzer.fixAllSafeIssues(json, Language.JSON)
    assertTrue(fixedJson.contains("\"name\": \"demo\""))
    assertFalse(fixedJson.contains(",\n}"))
  }
}
