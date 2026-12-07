#!/usr/bin/env node
/**
 * Hook `PreToolUse` do Claude Code (ferramenta Bash) do projeto. Nega o que as
 * rules `github-tracking` e `agent-orchestration` proíbem: criar issue ou PR
 * fora dos scripts de `tools/ai/github/`, pular o cache do Nx, deixar o daemon
 * do Gradle no ar e esperar processo com `pgrep -f` num laço.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

export const REASONS = {
  issueOrPr:
    'Issue e PR deste repositório nascem pelos scripts que aplicam a rule github-tracking ' +
    '(labels de tipo e de área, issue type, milestone, Project e relações): ' +
    '`node tools/ai/github/issue-create.mjs --help` e `node tools/ai/github/pr-create.mjs --help`.',
  skipNxCache:
    'Rode sem `--skip-nx-cache`: o cache do Nx (o Nx Cloud) é compartilhado entre o checkout ' +
    'principal e as worktrees, e o resultado já validado não precisa rodar de novo (rule agent-orchestration).',
  gradleDaemon:
    'Rode o Gradle com `--no-daemon` (ou pare o daemon com `./gradlew --stop` no mesmo comando): ' +
    'o daemon ocioso segura mais de 1 GB de memória (rule agent-orchestration).',
  pgrepLoop:
    'Espere pela notificação da tarefa em segundo plano ou por uma linha conhecida num log, com tempo ' +
    "limite (ex.: `timeout 600 sh -c 'until grep -q PRONTO saida.log; do sleep 2; done'`): o `pgrep -f` " +
    'acha a linha de comando do próprio laço e ele nunca termina (rule agent-orchestration).',
};

const MAX_NESTING = 3;
const SEGMENT_SEPARATOR = /\|\||&&|[;|\n]|\$\(|`/;
const EXECUTED_QUOTE =
  /(?:\b(?:ba|z|da)?sh\s+(?:-[a-zA-Z]+\s+)*-[a-zA-Z]*c|\S*heavy-run|\beval)\s+(?:'([^']*)'|"([^"]*)")/g;
const COMMAND_PREFIXES = [
  /^[({]\s*/,
  /^[A-Za-z_]\w*=\S*\s+/,
  /^(?:command|exec|sudo|nice|time|env)\s+/,
  /^timeout\s+(?:-\S+\s+)*\S+\s+/,
  /^flock\s+(?:-\S+\s+)*\S+\s+/,
  /^\S*heavy-run\s+/,
];

const GH_CREATE = /^gh\s+(?:-\S+\s+\S+\s+)*(?:issue|pr)\s+create\b/;
const GH_API = /^gh\s+api\b/;
const CREATION_PATH =
  /(?:^|\s)['"]?\/?repos\/[^\s/'"]+\/[^\s/'"]+\/(?:issues|pulls)['"]?(?=\s|$)/;
const EXPLICIT_METHOD = /(?:-X\s*|--method[\s=]+)['"]?([A-Za-z]+)/;
const FIELD_FLAG = /(?:^|\s)(?:-f|-F|--field|--raw-field|--input)(?=[\s=])/;
const GRAPHQL_CREATION = /\bcreate(?:Issue|PullRequest)\b/;
const HELP_FLAG = /(?:^|\s)(?:--help|-h)(?=\s|$)/;

const SKIP_NX_CACHE = /(?:^|[\s'"=])--skip-nx-cache(?=$|[\s'"=])/;

const GRADLE = /^(?:(?:ba|z)?sh\s+)?(?:\S*\/)?gradlew?(?=\s|$)/;
const GRADLE_HEAVY_TASK =
  /(?:^|:)[\w-]*(?:test|Test|build|Build|check|Check|spotless|Spotless|lock|Lock)[\w-]*$/;
const GRADLE_LOCK_FLAG = /^--(?:write|update)-locks$/;
const GRADLE_DAEMON_SAFE = /(?:^|\s)--(?:no-daemon|stop)(?=\s|$|['"])/;

const PGREP_WAIT_LOOP =
  /\b(?:until|while)\b[^;\n]*\bpgrep\b[^;\n]*\s-[a-zA-Z]*f/;

function stripPrefixes(segment) {
  let current = segment.trim();
  let previous;
  do {
    previous = current;
    for (const prefix of COMMAND_PREFIXES)
      current = current.replace(prefix, '');
  } while (current !== previous);
  return current;
}

/**
 * Os comandos de uma linha do Bash, cada um começando pelo programa, inclusive
 * os que um shell executa de dentro de aspas (`bash -c '...'`, `zsh -c "..."`,
 * `heavy-run '...'`, `eval '...'`); texto entre aspas de outro comando (o
 * padrão de um `grep`, a mensagem de um commit) não conta.
 */
export function commandsIn(command, depth = 0) {
  const text = command ?? '';
  const commands = text.split(SEGMENT_SEPARATOR).map(stripPrefixes);
  if (depth >= MAX_NESTING) return commands;
  for (const match of text.matchAll(EXECUTED_QUOTE)) {
    commands.push(...commandsIn(match[1] ?? match[2], depth + 1));
  }
  return commands;
}

function postsTo(command) {
  const method = EXPLICIT_METHOD.exec(command)?.[1]?.toUpperCase();
  if (method) return method === 'POST';
  return FIELD_FLAG.test(command);
}

function createsThroughApi(command) {
  if (!GH_API.test(command)) return false;
  if (/\bgraphql\b/.test(command)) return GRAPHQL_CREATION.test(command);
  return CREATION_PATH.test(command) && postsTo(command);
}

function createsIssueOrPrCommand(command) {
  if (HELP_FLAG.test(command)) return false;
  return GH_CREATE.test(command) || createsThroughApi(command);
}

function runsHeavyGradleTask(command) {
  if (!GRADLE.test(command)) return false;
  return command
    .split(/\s+/)
    .slice(1)
    .map((token) => token.replace(/['"]/g, ''))
    .some(
      (token) =>
        GRADLE_LOCK_FLAG.test(token) ||
        (!token.startsWith('-') && GRADLE_HEAVY_TASK.test(token)),
    );
}

/**
 * @returns {boolean} se o comando cria issue ou PR direto pelo `gh`
 */
export function createsIssueOrPr(command) {
  return commandsIn(command).some(createsIssueOrPrCommand);
}

/**
 * @returns {string[]} os motivos de negação do comando; vazio quando ele passa
 */
export function blockedReasons(command) {
  const text = command ?? '';
  const commands = commandsIn(text);
  const checks = [
    ['issueOrPr', commands.some(createsIssueOrPrCommand)],
    ['skipNxCache', SKIP_NX_CACHE.test(text)],
    [
      'gradleDaemon',
      commands.some(runsHeavyGradleTask) && !GRADLE_DAEMON_SAFE.test(text),
    ],
    ['pgrepLoop', PGREP_WAIT_LOOP.test(text)],
  ];
  return checks.filter(([, blocked]) => blocked).map(([key]) => REASONS[key]);
}

export function decide(event) {
  if (event?.tool_name !== 'Bash') return null;
  const reasons = blockedReasons(event.tool_input?.command);
  if (reasons.length === 0) return null;
  return {
    hookSpecificOutput: {
      hookEventName: 'PreToolUse',
      permissionDecision: 'deny',
      permissionDecisionReason: reasons.join('\n'),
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
