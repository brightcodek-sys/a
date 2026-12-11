package com.example.engine

import com.example.data.CodeFileEntity
import org.json.JSONArray
import org.json.JSONObject

data class CodeSymbolItem(
  val kind: String,
  val name: String,
  val line: Int,
)

sealed interface JsonPreviewResult {
  data class Valid(val formatted: String, val keyCount: Int) : JsonPreviewResult
  data class Invalid(val errorMessage: String) : JsonPreviewResult
}

object CodePreviewHelper {

  fun buildWebPreviewHtml(
    code: String,
    language: Language,
    fileName: String,
    workspaceFiles: List<CodeFileEntity>,
    isDarkTheme: Boolean,
  ): String {
    val bg = if (isDarkTheme) "#0D1117" else "#F8FAFC"
    val surface = if (isDarkTheme) "#161B22" else "#FFFFFF"
    val border = if (isDarkTheme) "#30363D" else "#CBD5E1"
    val fg = if (isDarkTheme) "#E6EDF3" else "#0F172A"
    val muted = if (isDarkTheme) "#8B949E" else "#475569"

    return when (language) {
      Language.HTML -> buildHtmlDocument(code, workspaceFiles)
      Language.CSS, Language.SCSS -> buildCssShowcaseHtml(code, fileName, bg, surface, border, fg, muted)
      Language.VUE -> buildVuePreviewHtml(code, fileName, bg, surface, border, fg, muted)
      Language.JAVASCRIPT, Language.TYPESCRIPT, Language.JSX ->
        buildScriptSandboxHtml(code, language, fileName, bg, surface, border, fg, muted)
      else -> ""
    }
  }

  private fun buildHtmlDocument(html: String, workspaceFiles: List<CodeFileEntity>): String {
    val cssFiles = workspaceFiles.filter {
      Language.fromFileName(it.name) in setOf(Language.CSS, Language.SCSS)
    }
    val jsFiles = workspaceFiles.filter {
      Language.fromFileName(it.name) == Language.JAVASCRIPT
    }

    val injectedStyles = cssFiles
      .filter { html.contains(it.name, ignoreCase = true) }
      .joinToString("\n") { "<style data-file=\"${it.name}\">\n${it.content}\n</style>" }

    val injectedScripts = jsFiles
      .filter { html.contains(it.name, ignoreCase = true) }
      .joinToString("\n") { "<script data-file=\"${it.name}\">\n${stripModuleSyntax(it.content)}\n</script>" }

    val baseHtml = if (html.contains("<html", ignoreCase = true)) {
      html
    } else {
      "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"></head><body>$html</body></html>"
    }

    var out = baseHtml
    if (injectedStyles.isNotEmpty()) {
      out = if (out.contains("</head>", ignoreCase = true)) {
        out.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "$injectedStyles\n</head>")
      } else {
        "$injectedStyles\n$out"
      }
    }
    if (injectedScripts.isNotEmpty()) {
      out = if (out.contains("</body>", ignoreCase = true)) {
        out.replaceFirst(Regex("</body>", RegexOption.IGNORE_CASE), "$injectedScripts\n</body>")
      } else {
        "$out\n$injectedScripts"
      }
    }
    return out
  }

  private fun buildCssShowcaseHtml(
    rawCss: String,
    fileName: String,
    bg: String,
    surface: String,
    border: String,
    fg: String,
    muted: String,
  ): String {
    // Support basic SCSS $variable substitution in preview
    val vars = mutableMapOf<String, String>()
    val cleanedLines = rawCss.lines().filter { line ->
      val varMatch = Regex("""^\s*(\$[A-Za-z_-][A-Za-z0-9_-]*)\s*:\s*([^;]+);""").find(line)
      if (varMatch != null) {
        vars[varMatch.groupValues[1]] = varMatch.groupValues[2].trim()
        false
      } else {
        !line.trim().startsWith("@import")
      }
    }
    var compiledCss = cleanedLines.joinToString("\n")
    vars.forEach { (k, v) -> compiledCss = compiledCss.replace(k, v) }

    val detectedClasses = Regex("""\.([A-Za-z_-][A-Za-z0-9_-]*)""")
      .findAll(compiledCss)
      .map { it.groupValues[1] }
      .distinct()
      .take(6)
      .toList()

    val dynamicNodes = if (detectedClasses.isEmpty()) {
      """<div class="card"><h2 class="card-title">CSS Live Preview</h2><p>Add rules in $fileName to see styled elements here.</p></div>"""
    } else {
      detectedClasses.joinToString("\n") { cls ->
        """<div class="$cls" style="margin-bottom:12px;">
          <strong class="${cls}-title">.${cls}</strong>
          <p>Sample preview block styled by <code>.$cls</code></p>
        </div>"""
      }
    }

    return """<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  body { margin:0; padding:16px; font-family: system-ui, -apple-system, sans-serif; background:$bg; color:$fg; }
  .lc-header { font-size:12px; color:$muted; margin-bottom:12px; border-bottom:1px solid $border; padding-bottom:8px; }
  button { padding:8px 14px; border-radius:8px; border:1px solid $border; background:#388BFD; color:#fff; font-weight:600; }
</style>
<style>
$compiledCss
</style>
</head>
<body>
  <div class="lc-header">Stylesheet Preview • $fileName</div>
  <main class="container shell">
    <div class="card">
      <h2 class="card-title">UI Component Card</h2>
      <p>Live CSS rules from <strong>$fileName</strong> apply directly to these elements.</p>
      <button type="button">Primary Action</button>
    </div>
    <div style="margin-top:14px;">$dynamicNodes</div>
  </main>
</body>
</html>"""
  }

  private fun buildVuePreviewHtml(
    code: String,
    fileName: String,
    bg: String,
    surface: String,
    border: String,
    fg: String,
    muted: String,
  ): String {
    val template = Regex("""<template\b[^>]*>([\s\S]*?)</template>""")
      .find(code)?.groupValues?.get(1)?.trim()
      ?: "<div class=\"card\">No &lt;template&gt; block found in $fileName</div>"
    val script = Regex("""<script\b[^>]*>([\s\S]*?)</script>""")
      .find(code)?.groupValues?.get(1)?.trim().orEmpty()
    val style = Regex("""<style\b[^>]*>([\s\S]*?)</style>""")
      .find(code)?.groupValues?.get(1)?.trim().orEmpty()

    val cleanScript = stripModuleSyntax(script)
    val escapedTemplate = template
      .replace("\\", "\\\\")
      .replace("`", "\\`")
      .replace("${'$'}", "\\${'$'}")

    return """<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  body { margin:0; padding:16px; font-family: system-ui, -apple-system, sans-serif; background:$bg; color:$fg; }
  .lc-badge { font-size:12px; color:$muted; margin-bottom:12px; display:flex; justify-content:space-between; }
  .lc-card { background:$surface; border:1px solid $border; border-radius:12px; padding:14px; }
  button { padding:8px 14px; border-radius:8px; border:1px solid $border; background:#42B883; color:#0B1320; font-weight:700; cursor:pointer; }
  ul { padding-left:20px; }
</style>
<style>
$style
</style>
</head>
<body>
  <div class="lc-badge"><span>Vue SFC Preview • $fileName</span><span id="lc-status">Mounted</span></div>
  <div id="vue-root" class="lc-card"></div>
  <script>
  (function() {
    var root = document.getElementById('vue-root');
    var listeners = [];
    function ref(v) { return { value: v, __isRef: true }; }
    function reactive(v) { return v; }
    function computed(fn) { return { get value() { return fn(); }, __isRef: true }; }
    function onMounted(fn) { try { fn(); } catch(e) { console.error(e.message); } }
    function watch() {}

    var state = {};
    try {
      var wrapped = new Function('ref', 'reactive', 'computed', 'onMounted', 'watch',
        ${JSONObject.quote(cleanScript + "\nreturn (function(){ var out = {}; " + extractDeclaredIdentifiers(cleanScript) + " return out; })();")}
      );
      state = wrapped(ref, reactive, computed, onMounted, watch) || {};
    } catch (err) {
      console.error('Vue script error: ' + err.message);
      document.getElementById('lc-status').textContent = 'Script Error';
    }

    function unwrap(v) { return (v && v.__isRef) ? v.value : v; }
    function evalExpr(expr) {
      var keys = Object.keys(state);
      var vals = keys.map(function(k) { return unwrap(state[k]); });
      try {
        return new Function(keys.join(','), 'return (' + expr + ');').apply(null, vals);
      } catch (e) {
        return '';
      }
    }
    function runAction(expr) {
      var keys = Object.keys(state);
      var vals = keys.map(function(k) { return state[k]; });
      try {
        var fn = evalExpr(expr);
        if (typeof fn === 'function') { fn(); render(); return; }
        var body = expr.replace(/\b([A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*)\b/g, function(m) {
          return (state[m] && state[m].__isRef) ? (m + '.value') : m;
        });
        new Function(keys.join(','), body).apply(null, vals);
        render();
      } catch (e) {
        console.error('Handler error: ' + e.message);
      }
    }

    function render() {
      var raw = `$escapedTemplate`;
      var doc = new DOMParser().parseFromString('<div id="__wrap">' + raw + '</div>', 'text/html');
      var wrap = doc.getElementById('__wrap');
      // Process v-for
      wrap.querySelectorAll('[v-for]').forEach(function(el) {
        var attr = el.getAttribute('v-for') || '';
        var m = attr.match(/^(\w+)\s+in\s+(.+)${'$'}/);
        if (!m) return;
        var itemVar = m[1];
        var listVal = evalExpr(m[2]);
        if (!Array.isArray(listVal)) return;
        var parent = el.parentNode;
        listVal.forEach(function(item) {
          var clone = el.cloneNode(true);
          clone.removeAttribute('v-for');
          clone.innerHTML = clone.innerHTML.replace(/\{\{\s*([^}]+?)\s*\}\}/g, function(_, e) {
            try {
              var keys = Object.keys(state).concat([itemVar]);
              var vals = Object.keys(state).map(function(k){ return unwrap(state[k]); }).concat([item]);
              return String(new Function(keys.join(','), 'return (' + e + ');').apply(null, vals));
            } catch (err) { return ''; }
          });
          parent.insertBefore(clone, el);
        });
        parent.removeChild(el);
      });
      // Interpolate remaining {{ expr }}
      var htmlOut = wrap.innerHTML.replace(/\{\{\s*([^}]+?)\s*\}\}/g, function(_, e) {
        var val = evalExpr(e);
        return val === undefined ? '' : String(val);
      });
      root.innerHTML = htmlOut;
      // Bind @click
      root.querySelectorAll('*').forEach(function(el) {
        Array.from(el.attributes).forEach(function(attr) {
          if (attr.name === '@click' || attr.name === 'v-on:click') {
            el.addEventListener('click', function() { runAction(attr.value); });
          }
        });
      });
    }
    render();
  })();
  </script>
</body>
</html>"""
  }

  private fun buildScriptSandboxHtml(
    code: String,
    language: Language,
    fileName: String,
    bg: String,
    surface: String,
    border: String,
    fg: String,
    muted: String,
  ): String {
    val prepared = stripModuleSyntax(code)
    return """<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  body { margin:0; padding:16px; font-family: system-ui, -apple-system, sans-serif; background:$bg; color:$fg; }
  .card { background:$surface; border:1px solid $border; border-radius:12px; padding:14px; margin-bottom:12px; }
  .title { font-size:13px; font-weight:700; color:$muted; margin-bottom:8px; }
  pre { margin:0; font-family: monospace; font-size:12.5px; white-space:pre-wrap; word-break:break-word; }
  .err { color:#F85149; }
</style>
</head>
<body>
  <div class="card">
    <div class="title">${language.displayName} Sandbox • $fileName</div>
    <div id="app"></div>
    <pre id="console-out">Executing...</pre>
  </div>
  <script>
  (function() {
    var out = document.getElementById('console-out');
    var logs = [];
    function fmt(args) {
      return Array.from(args).map(function(a) {
        if (typeof a === 'object') { try { return JSON.stringify(a, null, 2); } catch(e) {} }
        return String(a);
      }).join(' ');
    }
    var origLog = console.log;
    console.log = function() { logs.push('> ' + fmt(arguments)); origLog.apply(console, arguments); };
    console.warn = function() { logs.push('[warn] ' + fmt(arguments)); };
    console.error = function() { logs.push('[error] ' + fmt(arguments)); };
    try {
      var res = eval(${JSONObject.quote(prepared)});
      if (logs.length === 0 && res !== undefined) {
        logs.push('Returned: ' + String(res));
      } else if (logs.length === 0) {
        logs.push('Script evaluated with no console output.');
      }
      out.textContent = logs.join('\n');
    } catch (e) {
      out.className = 'err';
      out.textContent = 'Runtime error: ' + e.message;
    }
  })();
  </script>
</body>
</html>"""
  }

  private fun stripModuleSyntax(script: String): String {
    return script
      .replace(Regex("""^\s*import\s+[\s\S]*?;\s*$""", RegexOption.MULTILINE), "")
      .replace(Regex("""^\s*import\s+[^\n]*from\s+['"][^'"]+['"]\s*;?\s*$""", RegexOption.MULTILINE), "")
      .replace(Regex("""\bexport\s+default\s+"""), "")
      .replace(Regex("""\bexport\s+(?=(?:async\s+)?function|const|let|var|class|interface|type)"""), "")
      .replace(Regex("""\binterface\s+\w+\s*\{[\s\S]*?\}"""), "")
      .replace(Regex("""\btype\s+\w+\s*=[^;\n]+;?"""), "")
      .replace(Regex("""(:\s*(?:string|number|boolean|any|void|unknown)\b)"""), "")
  }

  private fun extractDeclaredIdentifiers(script: String): String {
    val names = Regex("""\b(?:const|let|var|function)\s+([A-Za-z_$][A-Za-z0-9_$]*)""")
      .findAll(script)
      .map { it.groupValues[1] }
      .distinct()
      .toList()
    return names.joinToString(" ") { "try { if (typeof $it !== 'undefined') out['$it'] = $it; } catch(e){}" }
  }

  fun parseJsonPreview(code: String): JsonPreviewResult {
    val trimmed = code.trim()
    if (trimmed.isEmpty()) return JsonPreviewResult.Invalid("Empty JSON document")
    return try {
      if (trimmed.startsWith("[")) {
        val arr = JSONArray(trimmed)
        JsonPreviewResult.Valid(arr.toString(2), arr.length())
      } else {
        val obj = JSONObject(trimmed)
        JsonPreviewResult.Valid(obj.toString(2), obj.length())
      }
    } catch (e: Exception) {
      JsonPreviewResult.Invalid(e.message ?: "Invalid JSON syntax")
    }
  }

  fun extractSymbols(code: String, language: Language): List<CodeSymbolItem> {
    val symbols = mutableListOf<CodeSymbolItem>()
    val lines = code.lines()
    lines.forEachIndexed { idx, line ->
      val lineNum = idx + 1
      when (language) {
        Language.PYTHON -> {
          Regex("""^\s*def\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(""").find(line)?.let {
            symbols += CodeSymbolItem("def", it.groupValues[1], lineNum)
          }
          Regex("""^\s*class\s+([A-Za-z_][A-Za-z0-9_]*)""").find(line)?.let {
            symbols += CodeSymbolItem("class", it.groupValues[1], lineNum)
          }
          Regex("""^\s*(?:import|from)\s+([A-Za-z_][A-Za-z0-9_.]*)""").find(line)?.let {
            symbols += CodeSymbolItem("import", it.groupValues[1], lineNum)
          }
        }
        Language.CPP -> {
          Regex("""^\s*#include\s+(<[^>]+>|"[^"]+")""").find(line)?.let {
            symbols += CodeSymbolItem("#include", it.groupValues[1], lineNum)
          }
          Regex("""^\s*(?:class|struct)\s+([A-Za-z_][A-Za-z0-9_]*)""").find(line)?.let {
            symbols += CodeSymbolItem("type", it.groupValues[1], lineNum)
          }
          Regex("""^\s*(?:[A-Za-z_:<>]+\s+)+([A-Za-z_][A-Za-z0-9_]*)\s*\([^;]*\)\s*(?:const)?\s*\{?""").find(line)?.let { m ->
            val fn = m.groupValues[1]
            if (fn !in setOf("if", "for", "while", "switch", "catch")) {
              symbols += CodeSymbolItem("fn", "$fn()", lineNum)
            }
          }
        }
        else -> {
          Regex("""\b(?:function|class)\s+([A-Za-z_$][A-Za-z0-9_$]*)""").find(line)?.let {
            symbols += CodeSymbolItem("fn", it.groupValues[1], lineNum)
          }
        }
      }
    }
    return symbols
  }
}
