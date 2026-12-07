#!/usr/bin/env node
/**
 * Hook `PreToolUse` do Claude Code (ferramenta Bash): nega a criação de issue
 * ou PR fora dos scripts de `tools/ai/github/`, que aplicam o registro completo
 * da rule `github-tracking`.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

export const REASON =
  'Issue e PR deste repositório nascem pelos scripts que aplicam a rule github-tracking ' +
  '(labels de tipo e de área, issue type, milestone, Project e relações): ' +
  '`node tools/ai/github/issue-create.mjs --help` e `node tools/ai/github/pr-create.mjs --help`.';

const SEGMENT_SEPARATOR = /\|\||&&|[;|\n]|\$\(|`/;
const ENV_PREFIX = /^(?:[A-Za-z_]\w*=\S*\s+)*(?:(?:command|exec|sudo)\s+)*/;
const GH_CREATE = /^gh\s+(?:-\S+\s+\S+\s+)*(?:issue|pr)\s+create\b/;
const GH_API = /^gh\s+api\b/;
const CREATION_PATH =
  /(?:^|\s)['"]?\/?repos\/[^\s/'"]+\/[^\s/'"]+\/(?:issues|pulls)['"]?(?=\s|$)/;
const EXPLICIT_METHOD = /(?:-X\s*|--method[\s=]+)['"]?([A-Za-z]+)/;
const FIELD_FLAG = /(?:^|\s)(?:-f|-F|--field|--raw-field|--input)(?=[\s=])/;
const GRAPHQL_CREATION = /\bcreate(?:Issue|PullRequest)\b/;
const HELP_FLAG = /(?:^|\s)(?:--help|-h)(?=\s|$)/;

function segments(command) {
  return command.split(SEGMENT_SEPARATOR).map((segment) =>
    segment
      .trim()
      .replace(/^[({]\s*/, '')
      .replace(ENV_PREFIX, ''),
  );
}

function postsTo(segment) {
  const method = EXPLICIT_METHOD.exec(segment)?.[1]?.toUpperCase();
  if (method) return method === 'POST';
  return FIELD_FLAG.test(segment);
}

function createsThroughApi(segment) {
  if (!GH_API.test(segment)) return false;
  if (/\bgraphql\b/.test(segment)) return GRAPHQL_CREATION.test(segment);
  return CREATION_PATH.test(segment) && postsTo(segment);
}

/**
 * @returns {boolean} se o comando cria issue ou PR direto pelo `gh`
 */
export function createsIssueOrPr(command) {
  return segments(command ?? '').some(
    (segment) =>
      !HELP_FLAG.test(segment) &&
      (GH_CREATE.test(segment) || createsThroughApi(segment)),
  );
}

export function decide(event) {
  if (event?.tool_name !== 'Bash') return null;
  if (!createsIssueOrPr(event.tool_input?.command)) return null;
  return {
    hookSpecificOutput: {
      hookEventName: 'PreToolUse',
      permissionDecision: 'deny',
      permissionDecisionReason: REASON,
    },
  };
}

export function main(input) {
  let event;
  try {
    event = JSON.parse(input);
  } catch {
    return '';
  }
  const decision = decide(event);
  return decision ? JSON.stringify(decision) : '';
}

if (
  process.argv[1] &&
  import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href
) {
  const output = main(readFileSync(0, 'utf8'));
  if (output) process.stdout.write(`${output}\n`);
}
