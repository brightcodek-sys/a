package com.example.data

import com.example.engine.Language

object StarterSamples {

  fun defaultFolders(now: Long = System.currentTimeMillis()): List<WorkspaceFolderEntity> = listOf(
    WorkspaceFolderEntity(path = "src", createdAt = now),
    WorkspaceFolderEntity(path = "styles", createdAt = now),
    WorkspaceFolderEntity(path = "python", createdAt = now),
    WorkspaceFolderEntity(path = "cpp", createdAt = now),
  )

  fun defaultFiles(now: Long = System.currentTimeMillis()): List<CodeFileEntity> = listOf(
    CodeFileEntity(
      name = "App.vue",
      folderPath = "src",
      languageName = Language.VUE.name,
      content = """<script setup>
import { computed } from 'vue';
import { unusedMixin } from './utils/legacy';
import { ref } from 'vue';
import UserBadge from './components/UserBadge.vue';
import '../styles/styles.css';

var apiVersion = 'v2';
let maxTasks = 4;

const tasks = ref([
  { id: 1, title: 'Audit accessibility tags', done: true },
  { id: 2, title: 'Sort ES module imports', done: false },
]);

const pendingCount = computed(() => {
  console.log('Recomputing pending tasks');
  if (tasks.value.length == 0) {
    return 0;
  }
  return tasks.value.filter(t => t.done == false).length;
});
</script>

<template>
  <main class="shell">
    <UserBadge :version="apiVersion" />
    <img src="/logo.svg">
    <ul class="task-list">
      <li v-for="task in tasks">{{ task.title }}</li>
    </ul>
    <button @click="pendingCount">Refresh ({{ maxTasks }})</button>
  </main>
</template>

<style scoped>
.shell {
  margin: 0px;
  color: #ffffff !important;
}
</style>""",
      updatedAt = now,
    ),
    CodeFileEntity(
      name = "index.html",
      folderPath = "",
      languageName = Language.HTML.name,
      content = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>LintCraft Web Studio</title>
  <script src="src/dashboard.js" defer></script>
  <link rel="stylesheet" href="styles/styles.css">
</head>
<body>
  <header class="hero" style="padding: 24px">
    <div class="card">
      <h1 class="card-title">LintCraft Studio</h1>
      <p>Live multi-device preview, local HTTP hosting, AI coding assistant &amp; Linux shell.</p>
      <a href="https://vuejs.org" target="_blank">Vue Docs</a>
      <button>Launch Workspace</button>
    </div>
  </header>
</body>
</html>""",
      updatedAt = now - 60_000L,
    ),
    CodeFileEntity(
      name = "dashboard.js",
      folderPath = "src",
      languageName = Language.JAVASCRIPT.name,
      content = """import { formatDate } from './utils/date';
import { unusedLogger } from './utils/legacy';
import { parseMetric } from './utils/date';
import { trackEvent } from '@/services/telemetry';
import axios from 'axios';

var baseUrl = 'https://api.example.com';

export async function loadDashboard(userName, isAdmin) {
  let greeting = 'Hello, ' + userName;
  console.log(greeting);

  if (isAdmin == false) {
    return { greeting, metrics: [] };
  }

  try {
    const res = await axios.get(baseUrl + '/metrics');
    trackEvent('dashboard_loaded', formatDate(res.data.date));
    return { greeting, metrics: res.data.items.map(parseMetric) };
  } catch (err) { }
}

export function isHealthyScore(score) {
  if (score >= 85) {
    return true;
  } else {
    return false;
  }
}""",
      updatedAt = now - 120_000L,
    ),
    CodeFileEntity(
      name = "styles.css",
      folderPath = "styles",
      languageName = Language.CSS.name,
      content = """@import './tokens.css';
@import 'https://fonts.googleapis.com/css2?family=Inter';
@import './tokens.css';

.card {
  padding: 0px 16px;
  background-color: #ffffff;
  color: #112233;
  border-radius: 12px;
}

.card-title {
  color: #112233 !important;
  margin-bottom: 0rem;
}""",
      updatedAt = now - 180_000L,
    ),
    CodeFileEntity(
      name = "analyzer.py",
      folderPath = "python",
      languageName = Language.PYTHON.name,
      content = """import requests
from typing import List
import os
import sys
from typing import Optional

def collect_scores(items=[]):
    total = 0
    for item in items:
        if item == None:
            continue
        print("Scoring item:", item)
        total += item * 42
    if total > 100:
        return True
    else:
        return False

try:
    result = collect_scores([2, 3, 4])
    print(f"Summary ready: {result}")
except Exception:
    pass
""",
      updatedAt = now - 240_000L,
    ),
    CodeFileEntity(
      name = "engine.cpp",
      folderPath = "cpp",
      languageName = Language.CPP.name,
      content = """#include <vector>
#include <iostream>
#include <string>
#include <iostream>

using namespace std;

int main() {
    int* buffer = new int(42);
    const char* label = NULL;
    bool enabled = true;

    if (enabled == true) {
        cout << "LintCraft C++ Runner active: " << *buffer << endl;
    }

    try {
        int score = (*buffer) * 2;
        cout << "Score=" << score << endl;
    } catch (...) {
    }

    delete buffer;
    return 0;
}
""",
      updatedAt = now - 300_000L,
    ),
  )

  fun templateFor(fileName: String, language: Language): String {
    val cleanBase = fileName.substringBeforeLast('.').ifBlank { "Component" }
    return when (language) {
      Language.HTML -> """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>$cleanBase</title>
  <link rel="stylesheet" href="./styles.css">
</head>
<body>
  <main>
    <h1>$cleanBase</h1>
    <button type="button">Get Started</button>
  </main>
</body>
</html>
"""
      Language.CSS, Language.SCSS -> """.container {
  display: grid;
  gap: 16px;
  padding: 24px;
  background-color: #0d1117;
  color: #e6edf3;
}
"""
      Language.JAVASCRIPT -> """export function init$cleanBase(name) {
  const label = `Initialized ${'$'}{name}`;
  return label;
}
"""
      Language.TYPESCRIPT -> """export interface ${cleanBase}Props {
  id: string;
  label: string;
}

export function format${cleanBase}(props: ${cleanBase}Props): string {
  return `${'$'}{props.id}: ${'$'}{props.label}`;
}
"""
      Language.JSX -> """import React from 'react';

export function $cleanBase({ title }) {
  return (
    <section className="panel">
      <h2>{title}</h2>
      <button type="button">Action</button>
    </section>
  );
}
"""
      Language.VUE -> """<script setup>
import { ref } from 'vue';

const count = ref(0);
</script>

<template>
  <section class="card">
    <h2>$cleanBase</h2>
    <button type="button" @click="count++">Count: {{ count }}</button>
  </section>
</template>

<style scoped>
.card {
  padding: 16px;
}
</style>
"""
      Language.JSON -> """{
  "name": "$cleanBase",
  "version": "1.0.0",
  "private": true
}
"""
      Language.PYTHON -> """def greet_${cleanBase.lowercase()}(name: str) -> str:
    return f"Hello from {name}!"

if __name__ == "__main__":
    message = greet_${cleanBase.lowercase()}("LintCraft")
    print(message)
"""
      Language.CPP -> """#include <iostream>
#include <string>

int main() {
    const std::string title = "$cleanBase";
    std::cout << "Running " << title << std::endl;
    return 0;
}
"""
    }
  }
}
