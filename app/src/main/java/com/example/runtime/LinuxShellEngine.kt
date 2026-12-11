package com.example.runtime

import android.system.Os
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LinuxShellResult(
  val outputLines: List<String>,
  val isError: Boolean = false,
  val newWorkingDir: String,
  val mutatedDisk: Boolean = false,
  val shouldClear: Boolean = false,
)

data class LinuxEnvInfo(
  val kernelSummary: String,
  val arch: String,
  val workspacePath: String,
  val freeDiskMb: Long,
)

object LinuxShellEngine {

  fun inspectEnvironment(workspaceRoot: File): LinuxEnvInfo {
    val uname = runCatching {
      val u = Os.uname()
      "${u.sysname} ${u.release} (${u.machine})"
    }.getOrElse {
      "${System.getProperty("os.name") ?: "Linux"} ${System.getProperty("os.version") ?: ""}"
    }
    val arch = System.getProperty("os.arch") ?: "aarch64"
    val freeMb = runCatching { workspaceRoot.usableSpace / (1024L * 1024L) }.getOrDefault(0L)
    return LinuxEnvInfo(
      kernelSummary = uname,
      arch = arch,
      workspacePath = workspaceRoot.absolutePath,
      freeDiskMb = freeMb,
    )
  }

  fun isLinuxCommand(verb: String): Boolean = verb in setOf(
    "pwd", "cd", "ls", "ll", "mkdir", "cp", "mv", "rm", "touch", "cat",
    "head", "tail", "wc", "tree", "find", "grep", "echo", "uname",
    "whoami", "id", "date", "df", "env", "printenv", "ps", "which", "chmod",
    "apt", "apt-get", "pkg", "sudo", "bash", "sh",
  )

  fun execute(
    rawCommand: String,
    workspaceRoot: File,
    currentWorkingDir: String,
  ): LinuxShellResult {
    if (!workspaceRoot.exists()) workspaceRoot.mkdirs()
    val trimmed = rawCommand.trim()
    if (trimmed.isEmpty()) {
      return LinuxShellResult(emptyList(), newWorkingDir = currentWorkingDir)
    }

    // Handle simple stdout redirection: echo "abc" > path or >> path
    val redirectAppend = trimmed.contains(">>")
    val redirectOverwrite = !redirectAppend && trimmed.contains(">")
    if ((redirectOverwrite || redirectAppend) && trimmed.startsWith("echo ")) {
      val sep = if (redirectAppend) ">>" else ">"
      val left = trimmed.substringBefore(sep).removePrefix("echo").trim().trim('"', '\'')
      val targetArg = trimmed.substringAfter(sep).trim()
      val target = resolveSafe(workspaceRoot, currentWorkingDir, targetArg)
        ?: return LinuxShellResult(listOf("Permission denied: path escapes /workspace"), true, currentWorkingDir)
      target.parentFile?.mkdirs()
      if (redirectAppend && target.exists()) {
        target.appendText("\n$left")
      } else {
        target.writeText(left + "\n")
      }
      return LinuxShellResult(
        outputLines = emptyList(),
        newWorkingDir = currentWorkingDir,
        mutatedDisk = true,
      )
    }

    val tokens = tokenize(trimmed)
    val verb = tokens.firstOrNull()?.lowercase() ?: return LinuxShellResult(emptyList(), newWorkingDir = currentWorkingDir)
    val args = tokens.drop(1)
    val cwdFile = resolveSafe(workspaceRoot, currentWorkingDir, ".") ?: workspaceRoot

    return when (verb) {
      "clear", "cls" -> LinuxShellResult(emptyList(), newWorkingDir = currentWorkingDir, shouldClear = true)

      "pwd" -> {
        val display = if (currentWorkingDir.isEmpty()) "/workspace" else "/workspace/$currentWorkingDir"
        LinuxShellResult(listOf(display), newWorkingDir = currentWorkingDir)
      }

      "cd" -> {
        val destArg = args.firstOrNull() ?: ""
        if (destArg.isEmpty() || destArg == "~" || destArg == "/workspace" || destArg == "/") {
          return LinuxShellResult(emptyList(), newWorkingDir = "")
        }
        val target = resolveSafe(workspaceRoot, currentWorkingDir, destArg)
          ?: return LinuxShellResult(listOf("cd: $destArg: Permission denied (sandboxed to /workspace)"), true, currentWorkingDir)
        if (!target.exists() || !target.isDirectory) {
          LinuxShellResult(listOf("cd: $destArg: No such directory"), true, currentWorkingDir)
        } else {
          val rel = target.relativeTo(workspaceRoot).invariantSeparatorsPath
          LinuxShellResult(emptyList(), newWorkingDir = if (rel == ".") "" else rel)
        }
      }

      "ls", "ll" -> {
        val showAll = verb == "ll" || args.any { it.startsWith("-") && ('a' in it || 'l' in it) }
        val pathArg = args.firstOrNull { !it.startsWith("-") } ?: "."
        val target = resolveSafe(workspaceRoot, currentWorkingDir, pathArg)
          ?: return LinuxShellResult(listOf("ls: cannot access '$pathArg': Permission denied"), true, currentWorkingDir)
        if (!target.exists()) {
          return LinuxShellResult(listOf("ls: cannot access '$pathArg': No such file or directory"), true, currentWorkingDir)
        }
        val entries = if (target.isDirectory) {
          target.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        } else {
          listOf(target)
        }
        if (entries.isEmpty()) {
          return LinuxShellResult(listOf("(empty directory)"), newWorkingDir = currentWorkingDir)
        }
        val lines = entries.map { entry ->
          if (showAll) {
            val type = if (entry.isDirectory) "d" else "-"
            val perm = "${type}rwxr-xr-x"
            val size = if (entry.isDirectory) "4096" else entry.length().toString()
            val suffix = if (entry.isDirectory) "/" else ""
            "$perm  ${size.padStart(6)}  ${entry.name}$suffix"
          } else {
            if (entry.isDirectory) "${entry.name}/" else entry.name
          }
        }
        LinuxShellResult(lines, newWorkingDir = currentWorkingDir)
      }

      "mkdir" -> {
        val dirArgs = args.filter { !it.startsWith("-") }
        if (dirArgs.isEmpty()) {
          return LinuxShellResult(listOf("mkdir: missing operand"), true, currentWorkingDir)
        }
        val out = mutableListOf<String>()
        var mutated = false
        dirArgs.forEach { arg ->
          val target = resolveSafe(workspaceRoot, currentWorkingDir, arg)
          if (target == null) {
            out += "mkdir: cannot create '$arg': Permission denied"
          } else if (target.mkdirs() || target.exists()) {
            mutated = true
          }
        }
        LinuxShellResult(out, newWorkingDir = currentWorkingDir, mutatedDisk = mutated)
      }

      "touch" -> {
        val fileArgs = args.filter { !it.startsWith("-") }
        if (fileArgs.isEmpty()) {
          return LinuxShellResult(listOf("touch: missing file operand"), true, currentWorkingDir)
        }
        fileArgs.forEach { arg ->
          val target = resolveSafe(workspaceRoot, currentWorkingDir, arg)
          if (target != null) {
            target.parentFile?.mkdirs()
            if (!target.exists()) target.writeText("")
            else target.setLastModified(System.currentTimeMillis())
          }
        }
        LinuxShellResult(emptyList(), newWorkingDir = currentWorkingDir, mutatedDisk = true)
      }

      "cp" -> {
        val clean = args.filter { !it.startsWith("-") }
        if (clean.size < 2) {
          return LinuxShellResult(listOf("cp: missing file operand"), true, currentWorkingDir)
        }
        val src = resolveSafe(workspaceRoot, currentWorkingDir, clean[0])
        val dst = resolveSafe(workspaceRoot, currentWorkingDir, clean[1])
        if (src == null || dst == null || !src.exists()) {
          return LinuxShellResult(listOf("cp: cannot stat '${clean[0]}': No such file"), true, currentWorkingDir)
        }
        val finalDst = if (dst.isDirectory) File(dst, src.name) else dst
        src.copyRecursively(finalDst, overwrite = true)
        LinuxShellResult(emptyList(), newWorkingDir = currentWorkingDir, mutatedDisk = true)
      }

      "mv" -> {
        val clean = args.filter { !it.startsWith("-") }
        if (clean.size < 2) {
          return LinuxShellResult(listOf("mv: missing file operand"), true, currentWorkingDir)
        }
        val src = resolveSafe(workspaceRoot, currentWorkingDir, clean[0])
        val dst = resolveSafe(workspaceRoot, currentWorkingDir, clean[1])
        if (src == null || dst == null || !src.exists()) {
          return LinuxShellResult(listOf("mv: cannot stat '${clean[0]}': No such file"), true, currentWorkingDir)
        }
        val finalDst = if (dst.isDirectory) File(dst, src.name) else dst
        finalDst.parentFile?.mkdirs()
        src.copyRecursively(finalDst, overwrite = true)
        src.deleteRecursively()
        LinuxShellResult(emptyList(), newWorkingDir = currentWorkingDir, mutatedDisk = true)
      }

      "rm" -> {
        val targets = args.filter { !it.startsWith("-") }
        if (targets.isEmpty()) {
          return LinuxShellResult(listOf("rm: missing operand"), true, currentWorkingDir)
        }
        val recursive = args.any { it.startsWith("-") && ('r' in it || 'R' in it) }
        val errors = mutableListOf<String>()
        var mutated = false
        targets.forEach { arg ->
          val target = resolveSafe(workspaceRoot, currentWorkingDir, arg)
          when {
            target == null || target == workspaceRoot -> errors += "rm: cannot remove '$arg': Permission denied"
            !target.exists() -> errors += "rm: cannot remove '$arg': No such file or directory"
            target.isDirectory && !recursive -> errors += "rm: cannot remove '$arg': Is a directory (use rm -r)"
            else -> {
              target.deleteRecursively()
              mutated = true
            }
          }
        }
        LinuxShellResult(errors, isError = errors.isNotEmpty(), newWorkingDir = currentWorkingDir, mutatedDisk = mutated)
      }

      "cat", "head", "tail", "wc" -> {
        val fileArgs = args.filter { !it.startsWith("-") }
        val targetArg = fileArgs.firstOrNull()
          ?: return LinuxShellResult(listOf("$verb: missing file operand"), true, currentWorkingDir)
        val target = resolveSafe(workspaceRoot, currentWorkingDir, targetArg)
        if (target == null || !target.exists() || !target.isFile) {
          return LinuxShellResult(listOf("$verb: $targetArg: No such file"), true, currentWorkingDir)
        }
        val lines = target.readLines()
        val out = when (verb) {
          "cat" -> lines
          "head" -> lines.take(10)
          "tail" -> lines.takeLast(10)
          "wc" -> {
            val words = target.readText().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size
            val bytes = target.length()
            listOf("${lines.size} lines  $words words  $bytes bytes  ${target.name}")
          }
          else -> lines
        }
        LinuxShellResult(out, newWorkingDir = currentWorkingDir)
      }

      "tree" -> {
        val out = mutableListOf("/workspace" + if (currentWorkingDir.isEmpty()) "" else "/$currentWorkingDir")
        buildTree(cwdFile, "", out)
        LinuxShellResult(out, newWorkingDir = currentWorkingDir)
      }

      "find" -> {
        val nameFilter = args.firstOrNull { !it.startsWith("-") }
        val hits = cwdFile.walkTopDown()
          .filter { it != cwdFile }
          .map { it.relativeTo(cwdFile).invariantSeparatorsPath }
          .filter { nameFilter == null || it.contains(nameFilter, ignoreCase = true) }
          .map { "./$it" }
          .toList()
        LinuxShellResult(if (hits.isEmpty()) listOf("(no matches)") else hits, newWorkingDir = currentWorkingDir)
      }

      "grep" -> {
        val clean = args.filter { !it.startsWith("-") }
        val pattern = clean.firstOrNull()
          ?: return LinuxShellResult(listOf("Usage: grep [-rn] <pattern> [path]"), true, currentWorkingDir)
        val searchRoot = clean.getOrNull(1)?.let { resolveSafe(workspaceRoot, currentWorkingDir, it) } ?: cwdFile
        val matches = mutableListOf<String>()
        searchRoot.walkTopDown().filter { it.isFile }.forEach { f ->
          val rel = f.relativeTo(workspaceRoot).invariantSeparatorsPath
          f.readLines().forEachIndexed { idx, line ->
            if (line.contains(pattern, ignoreCase = true)) {
              matches += "$rel:${idx + 1}: ${line.trim()}"
            }
          }
        }
        LinuxShellResult(if (matches.isEmpty()) listOf("(no matches for '$pattern')") else matches.take(80), newWorkingDir = currentWorkingDir)
      }

      "echo" -> LinuxShellResult(listOf(args.joinToString(" ").trim('"', '\'')), newWorkingDir = currentWorkingDir)

      "uname" -> {
        val info = inspectEnvironment(workspaceRoot)
        LinuxShellResult(listOf("${info.kernelSummary} ${info.arch} GNU/Linux-compat"), newWorkingDir = currentWorkingDir)
      }

      "whoami" -> LinuxShellResult(listOf("developer"), newWorkingDir = currentWorkingDir)

      "id" -> LinuxShellResult(listOf("uid=1000(developer) gid=1000(workspace) groups=1000(workspace)"), newWorkingDir = currentWorkingDir)

      "date" -> {
        val fmt = SimpleDateFormat("EEE MMM dd HH:mm:ss z yyyy", Locale.US)
        LinuxShellResult(listOf(fmt.format(Date())), newWorkingDir = currentWorkingDir)
      }

      "df" -> {
        val freeMb = workspaceRoot.usableSpace / (1024L * 1024L)
        val totalMb = workspaceRoot.totalSpace / (1024L * 1024L)
        val usedMb = (totalMb - freeMb).coerceAtLeast(0L)
        LinuxShellResult(
          listOf(
            "Filesystem     Size    Used   Avail  Mounted on",
            "/dev/workspace ${totalMb}M  ${usedMb}M  ${freeMb}M  /workspace",
          ),
          newWorkingDir = currentWorkingDir,
        )
      }

      "env", "printenv" -> {
        val envLines = listOf(
          "HOME=/workspace",
          "PWD=/workspace" + if (currentWorkingDir.isEmpty()) "" else "/$currentWorkingDir",
          "SHELL=/system/bin/sh",
          "LANG=en_US.UTF-8",
          "TERM=xterm-256color",
          "ARCH=${System.getProperty("os.arch") ?: "aarch64"}",
        )
        LinuxShellResult(envLines, newWorkingDir = currentWorkingDir)
      }

      "ps" -> LinuxShellResult(
        listOf(
          "  PID TTY      STAT   COMMAND",
          "    1 pts/0    Ss     lintcraft-ide",
          "   42 pts/0    Sl     analyzer-daemon",
          "   88 pts/0    S      localhost-httpd",
        ),
        newWorkingDir = currentWorkingDir,
      )

      "which" -> {
        val cmd = args.firstOrNull() ?: ""
        val builtIn = listOf("python3", "g++", "node", "prettier", "lint", "mcp", "ls", "grep", "find", "tree")
        val out = if (cmd in builtIn) "/usr/local/bin/$cmd" else "$cmd: not found in sandbox PATH"
        LinuxShellResult(listOf(out), isError = cmd !in builtIn, newWorkingDir = currentWorkingDir)
      }

      "chmod" -> LinuxShellResult(listOf("Mode updated in workspace context."), newWorkingDir = currentWorkingDir)

      "apt", "apt-get", "pkg", "sudo", "bash", "sh" -> {
        LinuxShellResult(
          listOf(
            "Note: Android isolates apps without root or unsigned native package installs.",
            "Built-in POSIX utilities (ls, cd, mkdir, cp, mv, rm, tree, grep, find, wc, uname, env, df) plus python3, node, prettier & C++ sandboxes are ready to use.",
          ),
          isError = false,
          newWorkingDir = currentWorkingDir,
        )
      }

      else -> LinuxShellResult(listOf("sh: $verb: command not found"), true, currentWorkingDir)
    }
  }

  private fun resolveSafe(root: File, cwd: String, rawArg: String): File? {
    val cleanArg = rawArg.replace("\\", "/")
    val base = if (cleanArg.startsWith("/workspace")) {
      File(root, cleanArg.removePrefix("/workspace").trimStart('/'))
    } else if (cleanArg.startsWith("/")) {
      File(root, cleanArg.trimStart('/'))
    } else if (cwd.isEmpty()) {
      File(root, cleanArg)
    } else {
      File(File(root, cwd), cleanArg)
    }
    val canonicalRoot = root.canonicalPath
    val canonicalTarget = base.canonicalPath
    if (canonicalTarget != canonicalRoot && !canonicalTarget.startsWith("$canonicalRoot${File.separator}")) {
      return null
    }
    return base
  }

  private fun buildTree(dir: File, prefix: String, out: MutableList<String>) {
    val children = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: return
    children.forEachIndexed { idx, child ->
      val last = idx == children.lastIndex
      val branch = if (last) "└── " else "├── "
      out += "$prefix$branch${child.name}${if (child.isDirectory) "/" else ""}"
      if (child.isDirectory) {
        buildTree(child, prefix + if (last) "    " else "│   ", out)
      }
    }
  }

  private fun tokenize(cmd: String): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var quote: Char? = null
    for (ch in cmd) {
      if (quote != null) {
        if (ch == quote) quote = null else cur.append(ch)
      } else {
        when (ch) {
          '"', '\'' -> quote = ch
          ' ', '\t' -> if (cur.isNotEmpty()) {
            result += cur.toString()
            cur.clear()
          }
          else -> cur.append(ch)
        }
      }
    }
    if (cur.isNotEmpty()) result += cur.toString()
    return result
  }
}
