package com.example.engine

enum class ExtensionCategory(val label: String) {
  PREVIEW("Preview"),
  FORMATTER("Formatters"),
  LANGUAGE("Languages"),
  AI_MCP("AI & MCP"),
  RUNTIME("Host & Linux"),
}

data class IdeExtension(
  val id: String,
  val name: String,
  val publisher: String,
  val version: String,
  val category: ExtensionCategory,
  val description: String,
  val capabilities: List<String>,
)

object ExtensionRegistry {
  const val EXT_LIVE_PREVIEW = "live_preview"
  const val EXT_DEVICE_FRAMES = "device_frames"
  const val EXT_PRETTIER = "prettier"
  const val EXT_PYTHON = "python_pack"
  const val EXT_CPP = "cpp_pack"
  const val EXT_ANTIGRAVITY = "antigravity"
  const val EXT_OPENAI = "openai_compat"
  const val EXT_MCP = "mcp_bridge"
  const val EXT_LOCALHOST = "local_host"
  const val EXT_LINUX = "linux_toolkit"

  val builtInExtensions: List<IdeExtension> = listOf(
    IdeExtension(
      id = EXT_LIVE_PREVIEW,
      name = "Live Preview",
      publisher = "LintCraft Core",
      version = "2.4.0",
      category = ExtensionCategory.PREVIEW,
      description = "Real-time WebView rendering for HTML, CSS/SCSS, Vue SFC, and JS/TS with console capture.",
      capabilities = listOf("HTML/CSS/Vue", "Console Strip", "Hot Reload"),
    ),
    IdeExtension(
      id = EXT_DEVICE_FRAMES,
      name = "Multi-Device Frame Preview",
      publisher = "LintCraft UI",
      version = "1.8.2",
      category = ExtensionCategory.PREVIEW,
      description = "Inspect how your code looks across Mobile, Tablet, Desktop, and Full viewports with rotation.",
      capabilities = listOf("390x844 Phone", "768x1024 Tablet", "1280x800 Desktop"),
    ),
    IdeExtension(
      id = EXT_PRETTIER,
      name = "Prettier Code Formatter",
      publisher = "Prettier Community",
      version = "3.3.1",
      category = ExtensionCategory.FORMATTER,
      description = "Opinionated code formatter normalizing indentation, spacing, quotes, and JSON structure.",
      capabilities = listOf("One-tap Format", "HTML/CSS/JS/Vue", "Python/C++/JSON"),
    ),
    IdeExtension(
      id = EXT_PYTHON,
      name = "Python Language Pack",
      publisher = "LintCraft Langs",
      version = "1.5.0",
      category = ExtensionCategory.LANGUAGE,
      description = "PEP8 diagnostics, import grouping, Python syntax highlighting, and on-device runner.",
      capabilities = listOf("PEP8 Lint", "Import Sort", "python3 Sandbox"),
    ),
    IdeExtension(
      id = EXT_CPP,
      name = "C++ IntelliSense & Runner",
      publisher = "LintCraft Langs",
      version = "1.4.0",
      category = ExtensionCategory.LANGUAGE,
      description = "Modern C++ checks (nullptr, smart pointers, #include ordering) and std::cout sandbox runner.",
      capabilities = listOf("Modern C++", "#include Sort", "C++ Sandbox"),
    ),
    IdeExtension(
      id = EXT_ANTIGRAVITY,
      name = "Antigravity AI Agent",
      publisher = "Antigravity Labs",
      version = "2.0.0",
      category = ExtensionCategory.AI_MCP,
      description = "Autonomous coding agent powered by Gemini (Firebase AI Logic) with workspace-aware edits & MCP tools.",
      capabilities = listOf("Streaming Chat", "Code Generation", "Auto Apply"),
    ),
    IdeExtension(
      id = EXT_OPENAI,
      name = "OpenAI Compatible Provider",
      publisher = "OpenAI / Custom",
      version = "1.2.0",
      category = ExtensionCategory.AI_MCP,
      description = "Connect your own OpenAI-compatible endpoint and API key as an optional assistant model backend.",
      capabilities = listOf("Custom Base URL", "BYO API Key", "GPT / Local LLM"),
    ),
    IdeExtension(
      id = EXT_MCP,
      name = "MCP Functions Bridge",
      publisher = "Model Context Protocol",
      version = "1.6.0",
      category = ExtensionCategory.AI_MCP,
      description = "Exposes workspace files, folders, linter, Prettier, terminal, and host status as MCP tool calls.",
      capabilities = listOf("10 MCP Tools", "JSON Payloads", "Agent Executable"),
    ),
    IdeExtension(
      id = EXT_LOCALHOST,
      name = "Localhost Dev Server",
      publisher = "LintCraft Runtime",
      version = "1.3.0",
      category = ExtensionCategory.RUNTIME,
      description = "Embedded HTTP/1.1 loopback server on 127.0.0.1 serving workspace files with live request logs.",
      capabilities = listOf("127.0.0.1:8080", "MIME Types", "Access Logs"),
    ),
    IdeExtension(
      id = EXT_LINUX,
      name = "Linux POSIX Toolkit",
      publisher = "LintCraft System",
      version = "1.7.0",
      category = ExtensionCategory.RUNTIME,
      description = "Disk-backed workspace environment supporting ls, tree, mkdir, grep, find, uname, env, and POSIX tools.",
      capabilities = listOf("Disk RootFS", "POSIX Shell", "System Info"),
    ),
  )

  val defaultEnabledIds: Set<String> = builtInExtensions.map { it.id }.toSet()
}
