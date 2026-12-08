#!/usr/bin/env node
import { mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';

import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import { ROOT } from './gh.mjs';
import {
  areaLabelsOf,
  branchProblem,
  closedIssues,
  formatProblems,
  PROJECT,
  parsePrTitle,
  REPO,
  typeLabelsOf,
} from './tracking.mjs';

const OPTIONS = {
  issue: { type: 'string' },
  title: { type: 'string' },
  'body-file': { type: 'string' },
  draft: { type: 'boolean', default: false },
  'dry-run': { type: 'boolean', default: false },
  help: { type: 'boolean', default: false },
};

export const USAGE = String.raw`Uso: node tools/ai/github/pr-create.mjs --issue <n> \
  --title "tipo(scope): [GH-<n>] descrição" --body-file <arquivo.md> \
  [--draft] [--dry-run]

Abre o PR em ${REPO} da branch atual para a branch principal declarada pelo
GitHub, pelo gh pr create --assignee @me, com o que a rule github-tracking
exige: o título pedido, a milestone e as labels de tipo e de área da issue e o
item no Project ${PROJECT.number} com Status In Progress. Recusa, sem criar
nada, quando a issue está incompleta, o título não passa no commitlint do
repositório, o corpo não tem "Closes #<n>" ou a branch não segue
tipo/GH-<n>-descricao-curta.

O PR nasce com um título provisório e recebe o título pedido logo em seguida,
pela API GraphQL: nenhum valor recebido vai como argumento de comando.
--dry-run confere tudo e mostra o que seria criado.`;

function argumentProblems(values) {
  const problems = [];
  if (!isPositiveInteger(values.issue)) {
    problems.push('falta --issue (o número da issue que o PR fecha)');
  }
  if (!values.title?.trim()) problems.push('falta --title');
  if (!values['body-file']) {
    problems.push('falta --body-file (arquivo com o corpo do PR)');
  }
  return problems;
}

function readIssue(github, number) {
  const issue = github.readIssue(number);
  const labels = issue.labels.nodes;
  return {
    state: issue.state,
    labels: labels.map((label) => label.name),
    labelIds: new Map(labels.map((label) => [label.name, label.id])),
    milestone: issue.milestone?.title ?? null,
    milestoneId: issue.milestone?.id ?? null,
  };
}

export function issueProblems(number, issue) {
  const problems = [];
  if (issue.state !== 'OPEN') problems.push(`a issue #${number} está fechada`);
  if (typeLabelsOf(issue.labels).length !== 1) {
    problems.push(`a issue #${number} precisa de exatamente uma label de tipo`);
  }
  if (areaLabelsOf(issue.labels).length === 0) {
    problems.push(`a issue #${number} não tem label de área`);
  }
  if (!issue.milestone) problems.push(`a issue #${number} não tem milestone`);
  return problems;
}

export function requestProblems({ number, title, body, head }, lintHeader) {
  const problems = [];
  const parsed = parsePrTitle(title);
  if (!parsed) {
    problems.push(
      `o título não segue \`tipo(scope): [GH-${number}] descrição\`: "${title}"`,
    );
  } else {
    if (parsed.issue !== number) {
      problems.push(
        `o título é da GH-${parsed.issue}, mas --issue é ${number}`,
      );
    }
    for (const error of lintHeader(parsed.commitHeader)) {
      problems.push(`o título não passa no commitlint: ${error}`);
    }
  }
  if (!closedIssues(body).includes(number)) {
    problems.push(`o corpo não tem \`Closes #${number}\``);
  }
  const branch = branchProblem(head, number);
  if (branch) problems.push(branch);
  return problems;
}

function currentBranch(run) {
  return run('git', ['branch', '--show-current'], { cwd: ROOT }).stdout.trim();
}

/**
 * Grava o corpo num arquivo que o próprio script cria no diretório temporário,
 * para o `gh pr create` ler sem o texto ir na linha de comando.
 */
export function writeBodyFile(body) {
  const directory = mkdtempSync(path.join(tmpdir(), 'pr-create-'));
  const file = path.join(directory, 'corpo.md');
  writeFileSync(file, body);
  return file;
}

function prepare(values, deps) {
  const number = Number(values.issue);
  const body = deps.readFile(values['body-file']);
  const head = currentBranch(deps.run);
  const issue = readIssue(deps.github, number);
  const repository = deps.github.repositoryInfo();
  const title = values.title.trim();
  const problems = [
    ...issueProblems(number, issue),
    ...requestProblems({ number, title, body, head }, deps.lintHeader),
  ];
  const labels = [...typeLabelsOf(issue.labels), ...areaLabelsOf(issue.labels)];
  return {
    number,
    title,
    head,
    base: repository.repository.defaultBranchRef.name,
    issue,
    labels,
    problems,
    body,
  };
}

function pullRequestNumber(url) {
  return Number(url.split('/').at(-1));
}

function finishPullRequest(github, pullRequestId, plan) {
  github.addLabels(
    pullRequestId,
    plan.labels.map((label) => plan.issue.labelIds.get(label)),
  );
  const itemId = github.addProjectItem(pullRequestId);
  github.setProjectFields(itemId, { Status: 'In Progress' });
}

function describePlan(plan) {
  return [
    `- ${plan.head} -> ${plan.base}; assignee: você`,
    `- labels: ${plan.labels.join(', ')}; milestone: ${plan.issue.milestone}`,
    `- Project ${PROJECT.number}: Status In Progress`,
  ].join('\n');
}

function openPullRequest(values, plan, deps) {
  return deps.github.openPullRequest({
    base: plan.base,
    head: plan.head,
    bodyFile: deps.writeBodyFile(plan.body),
    draft: values.draft,
  });
}

function productionDeps() {
  return { ...defaultDeps(), writeBodyFile };
}

export function main(argv, deps = productionDeps()) {
  const { values, usageError } = parseCli(argv, OPTIONS);
  if (usageError) {
    deps.error(`${usageError}\n\n${USAGE}`);
    return 2;
  }
  if (values.help) {
    deps.log(USAGE);
    return 0;
  }
  const missing = argumentProblems(values);
  if (missing.length > 0) {
    deps.error(formatProblems('O PR não foi criado:', missing));
    return 2;
  }

  let plan;
  try {
    plan = prepare(values, deps);
  } catch (error) {
    deps.error(`O PR não foi criado: ${error.message}`);
    return 1;
  }
  if (plan.problems.length > 0) {
    deps.error(formatProblems('O PR não foi criado:', plan.problems));
    return 2;
  }
  if (values['dry-run']) {
    deps.log(
      `Tudo certo para abrir o PR da #${plan.number}:\n${describePlan(plan)}`,
    );
    return 0;
  }

  let url;
  try {
    url = openPullRequest(values, plan, deps);
  } catch (error) {
    deps.error(`O PR não foi criado: ${error.message}`);
    return 1;
  }
  const number = pullRequestNumber(url);
  let pullRequestId;
  try {
    pullRequestId = deps.github.readPullRequest(number).id;
    deps.github.updatePullRequest(pullRequestId, {
      title: plan.title,
      milestoneId: plan.issue.milestoneId,
    });
  } catch (error) {
    deps.error(
      `O PR #${number} foi criado (${url}) com o título provisório, e o título e a milestone não foram aplicados: ${error.message}. Troque o título para "${plan.title}" e ponha a milestone "${plan.issue.milestone}" na página do PR; o check PR rules acusa até lá.`,
    );
    return 1;
  }
  try {
    finishPullRequest(deps.github, pullRequestId, plan);
  } catch (error) {
    deps.error(
      `O PR #${number} foi criado (${url}), mas faltou terminar: ${error.message}. Confira no próprio PR as labels e o Project ${PROJECT.number}.`,
    );
    return 1;
  }
  deps.log(`PR #${number} criado: ${url}\n${describePlan(plan)}`);
  return 0;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
