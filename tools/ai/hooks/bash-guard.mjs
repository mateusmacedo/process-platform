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

const SEPARATOR = Symbol('separator');
const SEPARATOR_CHARS = new Set([';', '\n', '&', '|', '(', ')', '`']);
const QUOTES = new Set(["'", '"']);
const BLANKS = new Set([' ', '\t', '\r']);
const MAX_NESTING = 3;

const WRAPPERS = new Set([
  'command',
  'exec',
  'sudo',
  'nice',
  'time',
  'env',
  'nohup',
]);
const WRAPPERS_WITH_ARGUMENT = new Set(['timeout', 'flock']);
const SHELLS = new Set(['sh', 'bash', 'zsh', 'dash']);
const GH_GLOBAL_WITH_VALUE = new Set(['-R', '--repo']);
const GH_HELP = new Set(['--help', '-h']);
const GH_FIELD_FLAGS = new Set([
  '-f',
  '-F',
  '--field',
  '--raw-field',
  '--input',
]);
const GH_CREATION_ENDPOINTS = new Set(['issues', 'pulls']);
const GRAPHQL_CREATIONS = ['createIssue', 'createPullRequest'];
const GRADLE_PROGRAMS = new Set(['gradle', 'gradlew']);
const GRADLE_HEAVY_WORDS = ['test', 'build', 'check', 'spotless', 'lock'];
const GRADLE_LOCK_FLAGS = new Set(['--write-locks', '--update-locks']);
const GRADLE_DAEMON_SAFE = new Set(['--no-daemon', '--stop']);
const WAIT_LOOPS = new Set(['until', 'while']);
const SKIP_NX_CACHE = '--skip-nx-cache';

function readQuoted(text, start, quote) {
  let value = '';
  let index = start;
  while (index < text.length && text[index] !== quote) {
    const escaped =
      quote === '"' && text[index] === '\\' && index + 1 < text.length;
    value += escaped ? text[index + 1] : text[index];
    index += escaped ? 2 : 1;
  }
  return { value, next: index + 1 };
}

function separatorLength(text, index) {
  if (text[index] === '$' && text[index + 1] === '(') return 2;
  return SEPARATOR_CHARS.has(text[index]) ? 1 : 0;
}

function blankLength(text, index) {
  if (text[index] === '\\' && text[index + 1] === '\n') return 2;
  return BLANKS.has(text[index]) ? 1 : 0;
}

/**
 * Palavras e separadores de uma linha de shell, com as aspas resolvidas.
 */
export function tokenize(text) {
  const tokens = [];
  let word = null;
  let index = 0;
  const flush = () => {
    if (word !== null) tokens.push(word);
    word = null;
  };
  while (index < text.length) {
    const separator = separatorLength(text, index);
    const blank = blankLength(text, index);
    if (QUOTES.has(text[index])) {
      const quoted = readQuoted(text, index + 1, text[index]);
      word = (word ?? '') + quoted.value;
      index = quoted.next;
    } else if (separator > 0) {
      flush();
      tokens.push(SEPARATOR);
      index += separator;
    } else if (blank > 0) {
      flush();
      index += blank;
    } else {
      word = (word ?? '') + text[index];
      index += 1;
    }
  }
  flush();
  return tokens;
}

function splitCommands(tokens) {
  const commands = [[]];
  for (const token of tokens) {
    if (token === SEPARATOR) commands.push([]);
    else commands.at(-1).push(token);
  }
  return commands.filter((words) => words.length > 0);
}

function isAssignment(word) {
  const equals = word.indexOf('=');
  return equals > 0 && /^[A-Za-z_]\w*$/.test(word.slice(0, equals));
}

function skipOptions(words, start) {
  let index = start;
  while (index < words.length && words[index].startsWith('-')) index += 1;
  return index;
}

function programStart(words) {
  let index = 0;
  while (index < words.length) {
    const word = words[index];
    if (isAssignment(word) || WRAPPERS.has(word)) index += 1;
    else if (WRAPPERS_WITH_ARGUMENT.has(word))
      index = skipOptions(words, index + 1) + 1;
    else break;
  }
  return words.slice(index);
}

function isShellCommandFlag(word) {
  return word.startsWith('-') && !word.startsWith('--') && word.includes('c');
}

function executedText(words) {
  const [program, ...rest] = words;
  if (path.basename(program) === 'heavy-run' || program === 'eval') {
    return rest.join(' ');
  }
  if (!SHELLS.has(program)) return null;
  const flag = rest.findIndex(isShellCommandFlag);
  return flag >= 0 ? (rest[flag + 1] ?? null) : null;
}

/**
 * Os comandos de uma linha do Bash, cada um como lista de palavras a partir do
 * programa, inclusive os que um shell executa de dentro de aspas (`bash -c`,
 * `zsh -c`, `heavy-run`, `eval`); texto entre aspas de outro comando (o padrão
 * de um `grep`, a mensagem de um commit) não vira comando.
 */
export function commandsIn(text = '', depth = 0) {
  const commands = splitCommands(tokenize(text))
    .map(programStart)
    .filter((words) => words.length > 0);
  if (depth >= MAX_NESTING) return commands;
  const nested = commands
    .map(executedText)
    .filter(Boolean)
    .flatMap((inner) => commandsIn(inner, depth + 1));
  return [...commands, ...nested];
}

function isCreationEndpoint(word) {
  const relative = word.startsWith('/') ? word.slice(1) : word;
  const parts = relative.split('/');
  return (
    parts.length === 4 &&
    parts[0] === 'repos' &&
    parts[1] !== '' &&
    parts[2] !== '' &&
    GH_CREATION_ENDPOINTS.has(parts[3])
  );
}

function apiMethod(words) {
  for (let index = 0; index < words.length; index += 1) {
    const word = words[index];
    if (word === '-X' || word === '--method') return words[index + 1] ?? '';
    if (word.startsWith('--method=')) return word.slice('--method='.length);
    if (word.startsWith('-X') && word.length > 2) return word.slice(2);
  }
  return null;
}

function apiCreates(words) {
  if (words.includes('graphql')) {
    return words.some((word) =>
      GRAPHQL_CREATIONS.some((mutation) => word.includes(mutation)),
    );
  }
  if (!words.some(isCreationEndpoint)) return false;
  const method = apiMethod(words);
  if (method !== null) return method.toUpperCase() === 'POST';
  return words.some((word) => GH_FIELD_FLAGS.has(word));
}

function createsIssueOrPrCommand(words) {
  if (words[0] !== 'gh' || words.some((word) => GH_HELP.has(word))) {
    return false;
  }
  let index = 1;
  while (index < words.length && words[index].startsWith('-')) {
    index += GH_GLOBAL_WITH_VALUE.has(words[index]) ? 2 : 1;
  }
  const [command, subcommand] = words.slice(index);
  if (command === 'api') return apiCreates(words.slice(index + 1));
  return (command === 'issue' || command === 'pr') && subcommand === 'create';
}

function isHeavyGradleTask(word) {
  if (GRADLE_LOCK_FLAGS.has(word)) return true;
  if (word.startsWith('-')) return false;
  const task = word.slice(word.lastIndexOf(':') + 1).toLowerCase();
  return GRADLE_HEAVY_WORDS.some((heavy) => task.includes(heavy));
}

function runsHeavyGradleTask(words) {
  const program = SHELLS.has(words[0]) ? words[1] : words[0];
  if (!GRADLE_PROGRAMS.has(path.basename(program ?? ''))) return false;
  return words.slice(1).some(isHeavyGradleTask);
}

function isPgrepFullMatchFlag(word) {
  return word.startsWith('-') && !word.startsWith('--') && word.includes('f');
}

function waitsWithPgrep(words) {
  if (!WAIT_LOOPS.has(words[0])) return false;
  const pgrep = words.indexOf('pgrep');
  return pgrep >= 0 && words.slice(pgrep + 1).some(isPgrepFullMatchFlag);
}

function skipsNxCache(words) {
  return words.some(
    (word) => word === SKIP_NX_CACHE || word.startsWith(`${SKIP_NX_CACHE}=`),
  );
}

/**
 * @returns {boolean} se o comando cria issue ou PR direto pelo `gh`
 */
export function createsIssueOrPr(command = '') {
  return commandsIn(command).some(createsIssueOrPrCommand);
}

/**
 * @returns {string[]} os motivos de negação do comando; vazio quando ele passa
 */
export function blockedReasons(command = '') {
  const commands = commandsIn(command);
  const keepsDaemon = !commands.some((words) =>
    words.some((word) => GRADLE_DAEMON_SAFE.has(word)),
  );
  const checks = [
    ['issueOrPr', commands.some(createsIssueOrPrCommand)],
    ['skipNxCache', commands.some(skipsNxCache)],
    ['gradleDaemon', keepsDaemon && commands.some(runsHeavyGradleTask)],
    ['pgrepLoop', commands.some(waitsWithPgrep)],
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
