#!/usr/bin/env node
// O Status das issues em trabalho (rule `github-tracking`): põe em andamento a
// issue e as mães dela, nos dois lugares (o Status da própria issue e o campo
// Status do Project), e grava o `Start date` que faltar.
import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import { ISSUE_STATUS, PROJECT } from './tracking.mjs';

const USAGE = `
Uso: node tools/ai/github/issue-progress.mjs --issue <n> [--issue <n> ...]
     node tools/ai/github/issue-progress.mjs --check

Marca como em andamento cada issue e as issues mãe dela: o Status da própria
issue, o Status no Project ${PROJECT.number} e o Start date de hoje (fuso de Brasília), só onde faltam.
Issue fechada e data já gravada não mudam. Rodar de novo não muda nada.
--check compara os dois Status em todas as issues abertas, sem mudar nada, e
termina com erro quando divergem ou quando falta a data da que está em andamento.
`.trim();

const IN_PROGRESS = 'In Progress';
const TIME_ZONE = 'America/Sao_Paulo';

function today(now) {
  return now.toLocaleDateString('sv-SE', { timeZone: TIME_ZONE });
}

function missingFields(item, now) {
  const fields = {};
  if (item.status !== IN_PROGRESS) fields.Status = IN_PROGRESS;
  if (!item.startDate) fields['Start date'] = today(now);
  return fields;
}

function startIssue(github, issue) {
  if (issue.status === ISSUE_STATUS[IN_PROGRESS]) return false;
  github.setIssueStatus(issue.id, ISSUE_STATUS[IN_PROGRESS]);
  return true;
}

function startInProject(github, item, now) {
  if (!item) return false;
  const fields = missingFields(item, now);
  if (Object.keys(fields).length === 0) return false;
  github.setProjectFields(item.id, fields);
  return true;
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
      const issueChanged = startIssue(github, issue);
      const projectChanged = startInProject(github, issue.item, now);
      if (issueChanged || projectChanged) changed.push(number);
      if (!issue.item) {
        problems.push(`#${number} está fora do Project ${PROJECT.number}`);
      }
    } catch (error) {
      problems.push(`#${number}: ${error.message}`);
    }
  }
  return { changed, problems };
}

function divergenceOf({ number, status, item }) {
  if (!item) return null;
  const expected = ISSUE_STATUS[item.status];
  if (status !== expected) {
    return `#${number}: Status ${status ?? 'vazio'} na issue e ${item.status ?? 'vazio'} no Project`;
  }
  if (item.status === IN_PROGRESS && !item.startDate) {
    return `#${number}: em andamento, sem o Start date`;
  }
  return null;
}

/**
 * Onde o Status da issue e o do Project divergem, nas issues abertas.
 * NOTE: a issue fora do Project (a resposta da pesquisa) não entra na conta.
 */
export function statusDivergences(github) {
  return github.readOpenIssuesProgress().map(divergenceOf).filter(Boolean);
}

function check(deps) {
  const divergences = statusDivergences(deps.github);
  for (const divergence of divergences) {
    deps.error(`issue-progress: ${divergence}`);
  }
  if (divergences.length > 0) return 1;
  deps.log('issues abertas: o Status da issue e o do Project batem');
  return 0;
}

export function main(argv, deps = defaultDeps(), now = new Date()) {
  const { values, usageError } = parseCli(argv, {
    issue: { type: 'string', multiple: true },
    check: { type: 'boolean' },
    help: { type: 'boolean' },
  });
  if (values?.help) {
    deps.log(USAGE);
    return 0;
  }
  if (values?.check && !values.issue) return check(deps);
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
  const references = changed.map((number) => `#${number}`);
  deps.log(
    changed.length === 0
      ? 'issues em andamento: nada a mudar'
      : `issues postas em andamento: ${references.join(', ')}`,
  );
  for (const problem of problems) deps.error(`issue-progress: ${problem}`);
  return problems.length === 0 ? 0 : 1;
}

if (isMain(import.meta.url)) {
  process.exitCode = main(process.argv.slice(2));
}
