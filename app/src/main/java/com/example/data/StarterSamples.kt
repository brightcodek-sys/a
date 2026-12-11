package com.example.data

import com.example.engine.Language

object StarterSamples {

  fun defaultFiles(now: Long = System.currentTimeMillis()): List<CodeFileEntity> = listOf(
    CodeFileEntity(
      name = "App.vue",
      languageName = Language.VUE.name,
      content = """<script setup>
import { computed } from 'vue';
import { unusedMixin } from './utils/legacy';
import { ref } from 'vue';
import UserBadge from './components/UserBadge.vue';
import './styles/theme.css';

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
      languageName = Language.HTML.name,
      content = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>LintCraft Web Studio</title>
  <script src="/scripts/analytics.js" defer></script>
  <link rel="stylesheet" href="/styles/reset.css">
  <link rel="stylesheet" href="/styles/app.css">
  <link rel="stylesheet" href="/styles/reset.css">
</head>
<body>
  <header class="hero" style="padding: 24px">
    <img src="/assets/banner.png">
    <a href="https://vuejs.org" target="_blank">Vue Docs</a>
    <button>Launch Workspace</button>
  </header>
</body>
</html>""",
      updatedAt = now - 60_000L,
    ),
    CodeFileEntity(
      name = "dashboard.js",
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
      languageName = Language.CSS.name,
      content = """@import './tokens.css';
@import 'https://fonts.googleapis.com/css2?family=Inter';
@import './tokens.css';

.card {
  padding: 0px 16px;
  background-color: #ffffff;
  border-radius: 12px;
}

.card-title {
  color: #112233 !important;
  margin-bottom: 0rem;
}""",
      updatedAt = now - 180_000L,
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
    }
  }
}
