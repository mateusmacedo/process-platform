#!/usr/bin/env node
import path from 'node:path';

import { defaultDeps, isMain, parseCli } from './cli.mjs';
import { ROOT } from './gh.mjs';
import { calculateMetrics } from './metrics-calculate.mjs';
import {
  collectMetricsData,
  httpGetJson,
  sonarProjectKey,
} from './metrics-fetch.mjs';
import { publishReport } from './metrics-issue.mjs';
import {
  REPORT_MAX_LENGTH,
  REPORT_TITLE,
  renderReport,
} from './metrics-render.mjs';
import { lastWeeks } from './metrics-time.mjs';
import { REPO } from './tracking.mjs';

const DEFAULT_WEEKS = '12';
const MAX_WEEKS = 52;
const SONAR_PROPERTIES = path.join(ROOT, 'sonar-project.properties');

const OPTIONS = {
  weeks: { type: 'string', default: DEFAULT_WEEKS },
  'dry-run': { type: 'boolean', default: false },
  help: { type: 'boolean', default: false },
};

export const USAGE = `Uso: node tools/ai/github/engineering-metrics.mjs [--weeks <1-${MAX_WEEKS}>] [--dry-run]

Calcula as métricas de engenharia (DORA, DevEx e SPACE) de ${REPO} a partir
dos PRs, commits, runs do CI, releases e issues do GitHub e da API pública do
SonarCloud, e grava o relatório com gráficos Mermaid na issue fixada
"${REPORT_TITLE}" (criada completa quando não existe). Roda toda segunda-feira
pelo workflow "Engineering metrics", só com o GITHUB_TOKEN.
--weeks    janela em semanas (padrão ${DEFAULT_WEEKS}); a última semana é parcial.
--dry-run  só imprime o relatório; não cria nem altera issue.
Precisa do gh autenticado (GH_TOKEN ou gh auth login).`;

export function metricsDeps() {
  return { ...defaultDeps(), fetchJson: httpGetJson, now: () => new Date() };
}

function weekCount(text) {
  const count = Number(text);
  return Number.isInteger(count) && count >= 1 && count <= MAX_WEEKS
    ? count
    : null;
}

async function buildReport(count, deps) {
  const now = deps.now();
  const data = await collectMetricsData({
    github: deps.github,
    fetchJson: deps.fetchJson,
    now,
    weeks: lastWeeks(now, count),
    sonarKey: sonarProjectKey(deps.readFile(SONAR_PROPERTIES)),
  });
  return renderReport(calculateMetrics(data), now);
}

function publishedLine(result) {
  const action = result.created ? 'criada' : 'atualizada';
  const lines = [`Relatório publicado na issue ${action}: ${result.url}`];
  if (result.created && result.milestone) {
    lines.push(`Milestone: ${result.milestone}.`);
  }
  if (result.created && !result.pinned) {
    lines.push(
      'Não foi possível fixar a issue com este token: fixe pela interface do GitHub (menu da issue, "Pin issue").',
    );
  }
  return lines.join('\n');
}

export async function main(argv, deps = metricsDeps()) {
  const { values, usageError } = parseCli(argv, OPTIONS);
  if (usageError) {
    deps.error(`${usageError}\n\n${USAGE}`);
    return 2;
  }
  if (values.help) {
    deps.log(USAGE);
    return 0;
  }
  const count = weekCount(values.weeks);
  if (count === null) {
    deps.error(`--weeks deve ser um inteiro de 1 a ${MAX_WEEKS}\n\n${USAGE}`);
    return 2;
  }
  try {
    const report = await buildReport(count, deps);
    const limit = deps.reportLimit ?? REPORT_MAX_LENGTH;
    if (report.length > limit) {
      throw new Error(
        `o relatório tem ${report.length} caracteres e o corpo da issue aceita até ${limit}; reduza --weeks`,
      );
    }
    if (values['dry-run']) {
      deps.log(report);
      deps.summary(report);
      return 0;
    }
    const line = publishedLine(publishReport(deps.github, report));
    deps.log(line);
    deps.summary(line);
    return 0;
  } catch (error) {
    deps.error(`Falha ao gerar ou publicar o relatório: ${error.message}`);
    return 1;
  }
}

if (isMain(import.meta.url))
  process.exitCode = await main(process.argv.slice(2));
