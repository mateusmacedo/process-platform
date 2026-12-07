#!/usr/bin/env node
import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import { checkPullRequest, formatProblems, REPO } from './tracking.mjs';

const OPTIONS = { pr: { type: 'string' } };

export const USAGE = `Uso: node tools/ai/github/check-pr.mjs --pr <n>

Confere o PR de ${REPO} contra a rule github-tracking (check "PR rules"):
título tipo(scope): [GH-<n>] descrição no commitlint do repositório, corpo com
"Closes #<n>" da mesma issue, uma label de tipo, ao menos uma label de área,
milestone e assignee. Sai com 1 e lista o que falta. PR aberto por bot (o
Renovate, por exemplo) fica de fora: ele não nasce de uma issue.`;

export function readPullRequest(github, number) {
  const pr = JSON.parse(
    github.gh([
      'pr',
      'view',
      String(number),
      '-R',
      REPO,
      '--json',
      'title,body,labels,milestone,assignees,author',
    ]),
  );
  return {
    author: pr.author,
    title: pr.title,
    body: pr.body,
    labels: pr.labels.map((label) => label.name),
    milestone: pr.milestone?.title ?? null,
    assignees: pr.assignees.map((assignee) => assignee.login),
  };
}

export function main(argv, deps = defaultDeps()) {
  const { values, usageError } = parseCli(argv, OPTIONS);
  if (usageError || !isPositiveInteger(values.pr)) {
    deps.error(USAGE);
    return 2;
  }
  const number = Number(values.pr);
  const pr = readPullRequest(deps.github, number);
  if (pr.author?.is_bot) {
    deps.log(`PR #${number} é do bot ${pr.author.login}: fica fora da rule.`);
    return 0;
  }
  const problems = checkPullRequest(pr, deps.lintHeader);
  if (problems.length === 0) {
    deps.log(`PR #${number}: segue a rule github-tracking.`);
    deps.summary(`PR #${number}: segue a rule github-tracking.`);
    return 0;
  }
  const report = `${formatProblems(
    `O PR #${number} não segue a rule github-tracking. Falta ajustar:`,
    problems,
  )}\n\nO modelo está em docs/guides/github.md e no .github/pull_request_template.md.`;
  deps.error(report);
  deps.summary(report);
  return 1;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
