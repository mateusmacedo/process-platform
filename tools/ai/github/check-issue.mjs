#!/usr/bin/env node
import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import { checkIssue, formatProblems, REPO } from './tracking.mjs';

const OPTIONS = { issue: { type: 'string' } };
const [OWNER, NAME] = REPO.split('/');

export const MARKER = '<!-- issue-rules -->';

export const USAGE = `Uso: node tools/ai/github/check-issue.mjs --issue <n>

Confere a issue de ${REPO} contra a rule github-tracking (workflow "Issue
rules"): uma label de tipo, o issue type coerente com ela, ao menos uma label
de área, milestone e responsável. Mantém um comentário só na issue com o que
falta, atualizado a cada mudança.`;

export function readIssue(github, number) {
  const issue = github.graphql(
    `query($owner:String!,$name:String!,$number:Int!){repository(owner:$owner,name:$name){issue(number:$number){
      issueType{name} milestone{title} labels(first:50){nodes{name}} assignees(first:20){nodes{login}}
    }}}`,
    { owner: OWNER, name: NAME, number },
  ).repository.issue;
  return {
    issueType: issue.issueType?.name ?? null,
    milestone: issue.milestone?.title ?? null,
    labels: issue.labels.nodes.map((label) => label.name),
    assignees: issue.assignees.nodes.map((assignee) => assignee.login),
  };
}

function findComment(github, number) {
  const ids = github.gh([
    'api',
    `repos/${REPO}/issues/${number}/comments`,
    '--paginate',
    '--jq',
    `.[] | select(.body | startswith("${MARKER}")) | .id`,
  ]);
  return ids.split('\n').find(Boolean) ?? null;
}

export function commentBody(problems) {
  if (problems.length === 0) {
    return `${MARKER}\n**Regras da issue**: tudo certo.`;
  }
  return `${MARKER}\n${formatProblems(
    '**Regras da issue**: falta ajustar:',
    problems,
  )}\n\nO modelo está na rule \`github-tracking\` e em \`docs/guides/github.md\`. Este comentário é atualizado a cada mudança na issue.`;
}

function writeComment(github, number, commentId, body) {
  if (commentId) {
    github.gh([
      'api',
      '--method',
      'PATCH',
      `repos/${REPO}/issues/comments/${commentId}`,
      '-f',
      `body=${body}`,
    ]);
    return;
  }
  github.gh([
    'api',
    '--method',
    'POST',
    `repos/${REPO}/issues/${number}/comments`,
    '-f',
    `body=${body}`,
  ]);
}

export function main(argv, deps = defaultDeps()) {
  const { values, usageError } = parseCli(argv, OPTIONS);
  if (usageError || !isPositiveInteger(values.issue)) {
    deps.error(USAGE);
    return 2;
  }
  const number = Number(values.issue);
  const problems = checkIssue(readIssue(deps.github, number));
  const commentId = findComment(deps.github, number);
  if (problems.length > 0 || commentId) {
    writeComment(deps.github, number, commentId, commentBody(problems));
  }
  const report =
    problems.length === 0
      ? `Issue #${number}: segue a rule github-tracking.`
      : formatProblems(`Issue #${number}: falta ajustar:`, problems);
  deps.log(report);
  deps.summary(report);
  return 0;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
