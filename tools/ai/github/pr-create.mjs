#!/usr/bin/env node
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
  base: { type: 'string' },
  head: { type: 'string' },
  draft: { type: 'boolean', default: false },
  'dry-run': { type: 'boolean', default: false },
  help: { type: 'boolean', default: false },
};

export const USAGE = String.raw`Uso: node tools/ai/github/pr-create.mjs --issue <n> \
  --title "tipo(scope): [GH-<n>] descrição" --body-file <arquivo.md> \
  [--base <branch>] [--head <branch>] [--draft] [--dry-run]

Abre o PR em ${REPO} pela branch atual (ou --head) com o que a rule
github-tracking exige: assignee @me, a label de tipo, as labels de área e a
milestone herdadas da issue, e o item no Project ${PROJECT.number} com Status
In Progress. Recusa, sem criar nada, quando a issue está incompleta, o título
não passa no commitlint do repositório, o corpo não tem "Closes #<n>" ou a
branch não segue tipo/GH-<n>-descricao-curta.

A base padrão é a branch principal declarada pelo GitHub.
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
  const issue = JSON.parse(
    github.gh([
      'issue',
      'view',
      String(number),
      '-R',
      REPO,
      '--json',
      'state,labels,milestone',
    ]),
  );
  return {
    state: issue.state,
    labels: issue.labels.map((label) => label.name),
    milestone: issue.milestone?.title ?? null,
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

function defaultBase(github) {
  return github.gh([
    'repo',
    'view',
    REPO,
    '--json',
    'defaultBranchRef',
    '--jq',
    '.defaultBranchRef.name',
  ]);
}

function prepare(values, deps) {
  const number = Number(values.issue);
  const body = deps.readFile(values['body-file']);
  const head = values.head ?? currentBranch(deps.run);
  const issue = readIssue(deps.github, number);
  const problems = [
    ...issueProblems(number, issue),
    ...requestProblems(
      { number, title: values.title.trim(), body, head },
      deps.lintHeader,
    ),
  ];
  const labels = [...typeLabelsOf(issue.labels), ...areaLabelsOf(issue.labels)];
  return { number, head, issue, labels, problems, body };
}

function createArgs(values, plan, base) {
  return [
    'pr',
    'create',
    '-R',
    REPO,
    '--assignee',
    '@me',
    '--base',
    base,
    '--head',
    plan.head,
    '--title',
    values.title.trim(),
    '--body-file',
    '-',
    ...plan.labels.flatMap((label) => ['--label', label]),
    '--milestone',
    plan.issue.milestone,
    ...(values.draft ? ['--draft'] : []),
  ];
}

function describePlan(plan, base) {
  return [
    `- ${plan.head} -> ${base}; assignee: você`,
    `- labels: ${plan.labels.join(', ')}; milestone: ${plan.issue.milestone}`,
    `- Project ${PROJECT.number}: Status In Progress`,
  ].join('\n');
}

export function main(argv, deps = defaultDeps()) {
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
  let base;
  try {
    plan = prepare(values, deps);
    base = values.base ?? defaultBase(deps.github);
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
      `Tudo certo para abrir o PR da #${plan.number}:\n${describePlan(plan, base)}`,
    );
    return 0;
  }

  let url;
  try {
    url = deps.github.gh(createArgs(values, plan, base), { input: plan.body });
  } catch (error) {
    deps.error(`O PR não foi criado: ${error.message}`);
    return 1;
  }
  try {
    const itemId = deps.github.addProjectItem(url);
    deps.github.setProjectFields(itemId, { Status: 'In Progress' });
  } catch (error) {
    deps.error(
      `O PR foi criado (${url}), mas não entrou no Project ${PROJECT.number}: ${error.message}`,
    );
    return 1;
  }
  deps.log(`PR criado: ${url}\n${describePlan(plan, base)}`);
  return 0;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
