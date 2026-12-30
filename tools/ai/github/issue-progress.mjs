#!/usr/bin/env node
// O Status das issues em trabalho no Project (rule `github-tracking`): põe em
// `In Progress` a issue e as mães dela, e grava o `Start date` que faltar.
import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import { PROJECT } from './tracking.mjs';

const USAGE = `
Uso: node tools/ai/github/issue-progress.mjs --issue <n> [--issue <n> ...]

Marca como em andamento, no Project ${PROJECT.number}, cada issue e as issues mãe dela:
Status In Progress e Start date de hoje (fuso de Brasília), só onde faltam.
Issue fechada e data já gravada não mudam. Rodar de novo não muda nada.
`.trim();

const TIME_ZONE = 'America/Sao_Paulo';

function today(now) {
  return now.toLocaleDateString('sv-SE', { timeZone: TIME_ZONE });
}

function missingFields(item, now) {
  const fields = {};
  if (item.status !== 'In Progress') fields.Status = 'In Progress';
  if (!item.startDate) fields['Start date'] = today(now);
  return fields;
}

/** Marca as issues e as mães delas; devolve o que mudou e o que não pôde mudar. */
export function markInProgress({ numbers, github, now = new Date() }) {
  const changed = [];
  const problems = [];
  const seen = new Set();
  const pending = [...numbers];
  while (pending.length > 0) {
    const number = pending.shift();
    if (seen.has(number)) continue;
    seen.add(number);
    try {
      const issue = github.readIssueProgress(number);
      if (issue.state === 'CLOSED') continue;
      if (issue.parent) pending.push(issue.parent);
      if (!issue.item) {
        problems.push(`#${number} está fora do Project ${PROJECT.number}`);
        continue;
      }
      const fields = missingFields(issue.item, now);
      if (Object.keys(fields).length === 0) continue;
      github.setProjectFields(issue.item.id, fields);
      changed.push(number);
    } catch (error) {
      problems.push(`#${number}: ${error.message}`);
    }
  }
  return { changed, problems };
}

export function main(argv, deps = defaultDeps(), now = new Date()) {
  const { values, usageError } = parseCli(argv, {
    issue: { type: 'string', multiple: true },
    help: { type: 'boolean' },
  });
  if (values?.help) {
    deps.log(USAGE);
    return 0;
  }
  const issues = values?.issue ?? [];
  if (usageError || issues.length === 0 || !issues.every(isPositiveInteger)) {
    deps.error(
      `${usageError ?? 'informe ao menos um --issue <n>'}\n\n${USAGE}`,
    );
    return 2;
  }
  const { changed, problems } = markInProgress({
    numbers: issues.map(Number),
    github: deps.github,
    now,
  });
  deps.log(
    changed.length === 0
      ? 'issues em andamento: nada a mudar'
      : `issues postas em andamento: ${changed.map((n) => `#${n}`).join(', ')}`,
  );
  for (const problem of problems) deps.error(`issue-progress: ${problem}`);
  return problems.length === 0 ? 0 : 1;
}

if (isMain(import.meta.url)) {
  process.exitCode = main(process.argv.slice(2));
}
