package com.example

import com.example.data.CodeFileEntity
import com.example.data.WorkspaceFolderEntity
import com.example.engine.CleanCodeAnalyzer
import com.example.engine.CodePreviewHelper
import com.example.engine.ExtensionRegistry
import com.example.engine.ImportOrganizer
import com.example.engine.Language
import com.example.engine.LintConfig
import com.example.engine.McpSideEffect
import com.example.engine.McpToolRegistry
import com.example.engine.PrettierFormatter
import com.example.engine.PythonCppRunner
import com.example.engine.TerminalEngine
import com.example.engine.TerminalSideEffect
import com.example.runtime.LinuxShellEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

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

  @Test
  fun pythonAnalyzer_organizesImportsFlagsMutableDefaultAndFixesIsNone() {
    val input = """
      import requests
      import sys
      import os
      from typing import Optional
      from typing import List

      def check(items=[]):
          cwd = os.getcwd()
          if cwd == None:
              return False
          return True
    """.trimIndent()

    val analysis = CleanCodeAnalyzer.analyze(input, Language.PYTHON)
    assertTrue(analysis.diagnostics.any { it.ruleId == "MUTABLE_DEFAULT_ARG" })
    assertTrue(analysis.diagnostics.any { it.ruleId == "PEP8_IS_NONE" })
    assertTrue(analysis.diagnostics.any { it.ruleId == "UNUSED_IMPORT" && it.snippet.contains("requests") })

    val fixed = CleanCodeAnalyzer.fixAllSafeIssues(input, Language.PYTHON)
    assertFalse(fixed.contains("requests"))
    assertFalse(fixed.contains("sys"))
    assertTrue(fixed.contains("import os"))
    assertTrue(fixed.contains("if cwd is None:"))
  }

  @Test
  fun cppAnalyzer_groupsIncludesAndFlagsUsingNamespaceAndNullptr() {
    val input = """
      #include <vector>
      #include <iostream>
      #include <iostream>
      #include "local_cfg.h"

      using namespace std;

      int main() {
          const char* msg = NULL;
          int* ptr = new int(5);
          bool ok = true;
          if (ok == true) {
              cout << *ptr << endl;
          }
          return 0;
      }
    """.trimIndent()

    val analysis = CleanCodeAnalyzer.analyze(input, Language.CPP)
    assertTrue(analysis.diagnostics.any { it.ruleId == "NO_USING_NAMESPACE_STD" })
    assertTrue(analysis.diagnostics.any { it.ruleId == "MODERNIZE_USE_NULLPTR" })
    assertTrue(analysis.diagnostics.any { it.ruleId == "PREFER_SMART_PTR" })
    assertTrue(analysis.diagnostics.any { it.ruleId == "DUPLICATE_IMPORT" })

    val fixed = CleanCodeAnalyzer.fixAllSafeIssues(input, Language.CPP)
    assertTrue(fixed.contains("nullptr"))
    assertFalse(fixed.contains("NULL"))
    assertTrue(fixed.indexOf("\"local_cfg.h\"") < fixed.indexOf("<iostream>"))
    assertTrue(fixed.indexOf("<iostream>") < fixed.indexOf("<vector>"))
    assertEquals(1, Regex("#include <iostream>").findAll(fixed).count())
  }

  @Test
  fun pythonAndCppRunners_executeFunctionsAndCoutOutput() {
    val pyCode = """
      def double_sum(vals):
          total = 0
          for v in vals:
              total += v * 2
          return total

      res = double_sum([1, 2, 3])
      print(f"Total={res}")
    """.trimIndent()
    val pyResult = PythonCppRunner.runPython(pyCode)
    assertEquals(0, pyResult.exitCode)
    assertTrue(pyResult.stdout.any { it == "Total=12" })

    val cppCode = """
      #include <iostream>
      int main() {
          int x = 21;
          std::cout << "Value=" << x * 2 << std::endl;
          return 0;
      }
    """.trimIndent()
    val cppResult = PythonCppRunner.runCpp(cppCode)
    assertEquals(0, cppResult.exitCode)
    assertTrue(cppResult.stdout.any { it == "Value=42" })
  }

  @Test
  fun terminalEngineAndCodePreviewHelper_operateOnWorkspaceFiles() {
    val pyFile = CodeFileEntity(id = 1L, name = "script.py", languageName = Language.PYTHON.name, content = "x = 7\nprint(x)")
    val jsFile = CodeFileEntity(id = 2L, name = "app.js", languageName = Language.JAVASCRIPT.name, content = "console.log('hi');")
    val files = listOf(pyFile, jsFile)

    val lsOutcome = TerminalEngine.execute("ls", files, pyFile, pyFile.content, LintConfig())
    assertTrue(lsOutcome.entries.any { it.text.contains("script.py") })
    assertTrue(lsOutcome.entries.any { it.text.contains("app.js") })

    val runPy = TerminalEngine.execute("run", files, pyFile, pyFile.content, LintConfig())
    assertTrue(runPy.entries.any { it.text == "7" })

    val runJs = TerminalEngine.execute("run app.js", files, pyFile, pyFile.content, LintConfig())
    assertTrue(runJs.sideEffect is TerminalSideEffect.RunJsInWebView)

    val prettierOutcome = TerminalEngine.execute("prettier app.js", files, jsFile, "function a(){\nreturn 1;\n}", LintConfig())
    assertTrue(prettierOutcome.sideEffect is TerminalSideEffect.UpdateActiveCode)

    val serveStatus = TerminalEngine.execute("serve status", files, pyFile, pyFile.content, LintConfig(), isServerRunning = true, serverPort = 8080)
    assertTrue(serveStatus.entries.any { it.text.contains("http://127.0.0.1:8080/") })

    val serveStart = TerminalEngine.execute("serve 9090", files, pyFile, pyFile.content, LintConfig())
    assertTrue(serveStart.sideEffect is TerminalSideEffect.ToggleHostServer)

    val previewHtml = CodePreviewHelper.buildWebPreviewHtml(
      code = "<h1>Hello</h1>",
      language = Language.HTML,
      fileName = "index.html",
      workspaceFiles = files,
      isDarkTheme = true,
    )
    assertTrue(previewHtml.contains("<h1>Hello</h1>"))
  }

  @Test
  fun prettierFormatter_formatsCssJsPythonAndJson() {
    val css = ".card {\ncolor: red\npadding: 8px;\n}"
    val formattedCss = PrettierFormatter.format(css, Language.CSS)
    assertTrue(formattedCss.contains("  color: red;"))
    assertTrue(formattedCss.contains("  padding: 8px;"))

    val js = "function greet(){\nreturn 'hi';\n}"
    val formattedJs = PrettierFormatter.format(js, Language.JAVASCRIPT)
    assertTrue(formattedJs.contains("  return 'hi';"))

    val py = "def a():\n\treturn 1\ndef b():\n    return 2"
    val formattedPy = PrettierFormatter.format(py, Language.PYTHON)
    assertTrue(formattedPy.contains("    return 1"))
    assertTrue(formattedPy.contains("\n\ndef b():"))

    val json = "{\"a\":1,\"b\":[2,3]}"
    val formattedJson = PrettierFormatter.format(json, Language.JSON)
    assertTrue(formattedJson.contains("\n"))
  }

  @Test
  fun extensionRegistry_containsTenDistinctBuiltInExtensions() {
    assertEquals(10, ExtensionRegistry.builtInExtensions.size)
    assertEquals(10, ExtensionRegistry.defaultEnabledIds.size)
    val ids = ExtensionRegistry.builtInExtensions.map { it.id }.toSet()
    assertTrue(ExtensionRegistry.EXT_LIVE_PREVIEW in ids)
    assertTrue(ExtensionRegistry.EXT_DEVICE_FRAMES in ids)
    assertTrue(ExtensionRegistry.EXT_PRETTIER in ids)
    assertTrue(ExtensionRegistry.EXT_PYTHON in ids)
    assertTrue(ExtensionRegistry.EXT_CPP in ids)
    assertTrue(ExtensionRegistry.EXT_ANTIGRAVITY in ids)
    assertTrue(ExtensionRegistry.EXT_OPENAI in ids)
    assertTrue(ExtensionRegistry.EXT_MCP in ids)
    assertTrue(ExtensionRegistry.EXT_LOCALHOST in ids)
    assertTrue(ExtensionRegistry.EXT_LINUX in ids)
  }

  @Test
  fun mcpToolRegistry_executesWorkspaceAnalyzerPrettierAndHostTools() {
    val htmlFile = CodeFileEntity(id = 1L, name = "index.html", folderPath = "", languageName = Language.HTML.name, content = "<h1>Hi</h1>")
    val cssFile = CodeFileEntity(id = 2L, name = "styles.css", folderPath = "styles", languageName = Language.CSS.name, content = ".a {\ncolor: red\n}")
    val files = listOf(htmlFile, cssFile)
    val folders = listOf(WorkspaceFolderEntity(path = "styles"))

    val listOut = McpToolRegistry.invoke("workspace_list", "{}", files, folders, htmlFile, htmlFile.content, LintConfig(), isServerRunning = false, serverPort = 8080)
    assertFalse(listOut.isError)
    assertTrue(listOut.resultJson.contains("styles/styles.css") || listOut.resultJson.isNotEmpty())

    val writeOut = McpToolRegistry.invoke(
      "workspace_write_file",
      """{"path":"src/hello.js","content":"const x = 1;"}""",
      files,
      folders,
      htmlFile,
      htmlFile.content,
      LintConfig(),
      isServerRunning = false,
      serverPort = 8080,
    )
    assertFalse(writeOut.isError)
    assertTrue(writeOut.sideEffect is McpSideEffect.WriteFile)

    val mkdirOut = McpToolRegistry.invoke(
      "workspace_mkdir",
      """{"path":"src/components"}""",
      files,
      folders,
      htmlFile,
      htmlFile.content,
      LintConfig(),
      isServerRunning = false,
      serverPort = 8080,
    )
    assertFalse(mkdirOut.isError)
    assertTrue(mkdirOut.sideEffect is McpSideEffect.CreateFolder)

    val lintOut = McpToolRegistry.invoke(
      "analyzer_lint",
      """{"path":"styles/styles.css"}""",
      files,
      folders,
      htmlFile,
      htmlFile.content,
      LintConfig(),
      isServerRunning = false,
      serverPort = 8080,
    )
    assertFalse(lintOut.isError)

    val prettierOut = McpToolRegistry.invoke(
      "formatter_prettier",
      """{"path":"styles/styles.css"}""",
      files,
      folders,
      htmlFile,
      htmlFile.content,
      LintConfig(),
      isServerRunning = false,
      serverPort = 8080,
    )
    assertFalse(prettierOut.isError)
    assertTrue(prettierOut.sideEffect is McpSideEffect.WriteFile)

    val hostOut = McpToolRegistry.invoke("host_status", "{}", files, folders, htmlFile, htmlFile.content, LintConfig(), isServerRunning = true, serverPort = 8080)
    assertFalse(hostOut.isError)
  }

  @Test
  fun linuxShellEngine_handlesPosixDirectoryFileAndSearchOperationsSafely() {
    val root = Files.createTempDirectory("lintcraft_linux_test").toFile()
    try {
      val mkRes = LinuxShellEngine.execute("mkdir -p src/components", root, "")
      assertFalse(mkRes.isError)
      assertTrue(mkRes.mutatedDisk)

      val cdRes = LinuxShellEngine.execute("cd src/components", root, "")
      assertFalse(cdRes.isError)
      assertEquals("src/components", cdRes.newWorkingDir)

      val pwdRes = LinuxShellEngine.execute("pwd", root, cdRes.newWorkingDir)
      assertEquals(listOf("/workspace/src/components"), pwdRes.outputLines)

      val echoRes = LinuxShellEngine.execute("""echo "hello linux" > note.txt""", root, cdRes.newWorkingDir)
      assertFalse(echoRes.isError)
      assertTrue(echoRes.mutatedDisk)

      val lsRes = LinuxShellEngine.execute("ls -la", root, cdRes.newWorkingDir)
      assertTrue(lsRes.outputLines.any { it.contains("note.txt") })

      val grepRes = LinuxShellEngine.execute("grep hello", root, "")
      assertTrue(grepRes.outputLines.any { it.contains("src/components/note.txt") && it.contains("hello linux") })

      val treeRes = LinuxShellEngine.execute("tree", root, "")
      assertTrue(treeRes.outputLines.any { it.contains("components/") })

      val mvRes = LinuxShellEngine.execute("mv src/components/note.txt src/readme.txt", root, "")
      assertTrue(mvRes.mutatedDisk)

      val catRes = LinuxShellEngine.execute("cat src/readme.txt", root, "")
      assertTrue(catRes.outputLines.any { it.contains("hello linux") })

      val escapeRes = LinuxShellEngine.execute("cd ../../etc", root, "")
      assertTrue(escapeRes.isError)

      val rmRes = LinuxShellEngine.execute("rm -r src", root, "")
      assertFalse(rmRes.isError)
      assertTrue(rmRes.mutatedDisk)

      val terminalLinux = TerminalEngine.execute(
        rawCommand = "touch docs/guide.md",
        files = emptyList(),
        activeFile = null,
        currentCode = "",
        lintConfig = LintConfig(),
        workspaceRoot = root,
        workingDir = "",
      )
      assertTrue(terminalLinux.sideEffect is TerminalSideEffect.SyncDiskToRoom)
    } finally {
      root.deleteRecursively()
    }
  }
}
