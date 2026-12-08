#!/usr/bin/env node
import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import { checkIssue, formatProblems, REPO, SURVEY_LABEL } from './tracking.mjs';

const OPTIONS = { issue: { type: 'string' } };

export const MARKER = '<!-- issue-rules -->';

export const USAGE = `Uso: node tools/ai/github/check-issue.mjs --issue <n>

Confere a issue de ${REPO} contra a rule github-tracking (workflow "Issue
rules"): uma label de tipo, o issue type coerente com ela, ao menos uma label
de área, milestone e responsável. Mantém um comentário só na issue com o que
falta, atualizado a cada mudança. Issue com a label ${SURVEY_LABEL} (resposta da
pesquisa de experiência, que não é trabalho) fica de fora.`;

export function readIssue(github, number) {
  const issue = github.readIssue(number);
  return {
    id: issue.id,
    issueType: issue.issueType?.name ?? null,
    milestone: issue.milestone?.title ?? null,
    labels: issue.labels.nodes.map((label) => label.name),
    assignees: issue.assignees.nodes.map((assignee) => assignee.login),
    commentId:
      issue.comments.nodes.find((comment) => comment.body.startsWith(MARKER))
        ?.id ?? null,
  };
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

export function main(argv, deps = defaultDeps()) {
  const { values, usageError } = parseCli(argv, OPTIONS);
  if (usageError || !isPositiveInteger(values.issue)) {
    deps.error(USAGE);
    return 2;
  }
  const number = Number(values.issue);
  const issue = readIssue(deps.github, number);
  if (issue.labels.includes(SURVEY_LABEL)) {
    const line = `Issue #${number}: tem a label ${SURVEY_LABEL} (resposta da pesquisa de experiência) e fica fora da rule github-tracking.`;
    deps.log(line);
    deps.summary(line);
    return 0;
  }
  const problems = checkIssue(issue);
  const body = commentBody(problems);
  if (issue.commentId) deps.github.updateComment(issue.commentId, body);
  else if (problems.length > 0) deps.github.addComment(issue.id, body);
  const report =
    problems.length === 0
      ? `Issue #${number}: segue a rule github-tracking.`
      : formatProblems(`Issue #${number}: falta ajustar:`, problems);
  deps.log(report);
  deps.summary(report);
  return 0;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
