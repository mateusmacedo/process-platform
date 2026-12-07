#!/usr/bin/env node
import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import { REPO, typeLabelForBranch, typeLabelsOf } from './tracking.mjs';

const OPTIONS = { pr: { type: 'string' } };

export const USAGE = `Uso: node tools/ai/github/pr-type-label.mjs --pr <n>

Põe no PR de ${REPO} a label de tipo do prefixo da branch (feat -> Feature,
fix -> Bug, refactor -> Refactor, perf -> Improvement, docs -> Docs,
test -> Tests, chore -> Chore), só quando o PR ainda não tem label de tipo:
a label herdada da issue pelo pr-create vale mais que o prefixo.`;

export function main(argv, deps = defaultDeps()) {
  const { values, usageError } = parseCli(argv, OPTIONS);
  if (usageError || !isPositiveInteger(values.pr)) {
    deps.error(USAGE);
    return 2;
  }
  const number = values.pr;
  const pr = JSON.parse(
    deps.github.gh([
      'pr',
      'view',
      number,
      '-R',
      REPO,
      '--json',
      'labels,headRefName',
    ]),
  );
  const current = typeLabelsOf(pr.labels.map((label) => label.name));
  if (current.length > 0) {
    deps.log(`PR #${number}: já tem a label de tipo ${current.join(', ')}.`);
    return 0;
  }
  const label = typeLabelForBranch(pr.headRefName);
  if (!label) {
    deps.log(
      `PR #${number}: a branch ${pr.headRefName} não tem prefixo de tipo.`,
    );
    return 0;
  }
  deps.github.gh(
    [
      'api',
      '--method',
      'POST',
      `repos/${REPO}/issues/${number}/labels`,
      '--input',
      '-',
    ],
    { input: JSON.stringify({ labels: [label] }) },
  );
  deps.log(
    `PR #${number}: label de tipo ${label}, pela branch ${pr.headRefName}.`,
  );
  return 0;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
