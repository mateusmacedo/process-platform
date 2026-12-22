#!/usr/bin/env node
/**
 * Hook `PreToolUse` do Claude Code (ferramenta Bash) do projeto. Nega o que as
 * rules `github-tracking`, `agent-orchestration` e `floci-only` proíbem: criar
 * issue ou PR fora dos scripts de `tools/ai/github/`, pular o cache do Nx,
 * deixar o daemon do Gradle no ar, esperar processo com `pgrep -f` num laço e
 * subir servidor fora do Floci.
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
  hostServer:
    'Nada sobe no host nem no Docker do host: toda a infraestrutura sobe no Floci (rule floci-only, ADR 0050). ' +
    'O painel e o BFF sobem por `pnpm nx dev backoffice`, as APIs por `pnpm nx deploy <projeto>` e os workers ' +
    'por `pnpm nx docker:run <projeto>`; a CLI de uso único roda com `docker run --rm`.',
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
const SHELLS = new Set([
  'sh',
  'bash',
  'zsh',
  'dash',
  'ksh',
  'fish',
  'csh',
  'tcsh',
  'su',
]);
const SHELL_READERS = new Set(['eval', 'source', '.', 'xargs', 'heavy-run']);
const HEREDOC_OPENING =
  /(?<!<)<<(-?)[ \t]*(?:'([^'\n]+)'|"([^"\n]+)"|\\([^\s;&|()<>]+))/;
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
const PACKAGE_RUNNERS = new Set([
  'pnpm',
  'npx',
  'yarn',
  'npm',
  'bunx',
  'exec',
  'dlx',
]);
const SHELL_KEYWORDS = new Set([
  'if',
  'then',
  'else',
  'elif',
  'do',
  'while',
  'until',
  '!',
  '{',
]);
const NX_TARGET_FLAGS = new Set(['-t', '--target', '--targets']);
const QUARKUS_HOST_TASKS = new Set([
  'quarkusdev',
  'quarkusrun',
  'quarkusremotedev',
]);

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

function isShellReader(program) {
  const name = path.basename(program);
  return SHELLS.has(name) || SHELL_READERS.has(name);
}

function readsShellFrom(line) {
  const words = tokenize(line).filter((token) => typeof token === 'string');
  return words.some(isShellReader) || line.trimEnd().endsWith('|');
}

function quotedHeredocOn(line) {
  const opening = HEREDOC_OPENING.exec(line);
  if (opening === null) return null;
  const [, dash, single, double, escaped] = opening;
  return { delimiter: single ?? double ?? escaped, indented: dash === '-' };
}

function closingLineOf(lines, from, { delimiter, indented }) {
  const closes = (line) =>
    (indented ? line.replace(/^\t+/, '') : line) === delimiter;
  return lines.findIndex((line, index) => index >= from && closes(line));
}

function endsWithLineContinuation(line) {
  let trailingBackslashes = 0;
  while (line[line.length - 1 - trailingBackslashes] === '\\') {
    trailingBackslashes += 1;
  }
  return trailingBackslashes % 2 === 1;
}

function lastPhysicalLineOf(lines, first) {
  let last = first;
  while (last < lines.length - 1 && endsWithLineContinuation(lines[last])) {
    last += 1;
  }
  return last;
}

/**
 * WHY: o corpo de um heredoc com delimitador entre aspas é texto, mas o
 * `tokenize` o leria como comandos. O corpo só sai com a linha de fechamento
 * presente e sem um shell na linha lógica (as linhas ligadas por `\`, como o
 * shell as lê) nem pipe que segue na linha de baixo. Sem aspas o corpo fica: a
 * crase e o `$()` executam de verdade. Limites aceitos: um `<<'X'` dentro de
 * uma string, com a linha de fechamento adiante, também apaga o corpo, e um
 * leitor fora da lista (`sudo -s`, `exec $SHELL`, `ssh`) o deixa escapar.
 */
function withoutQuotedHeredocBodies(text) {
  const lines = text.split('\n');
  const kept = [];
  let index = 0;
  while (index < lines.length) {
    const last = lastPhysicalLineOf(lines, index);
    const physicalLines = lines.slice(index, last + 1);
    const logicalLine = physicalLines.join('\n');
    kept.push(...physicalLines);
    index = last + 1;
    const heredoc = quotedHeredocOn(logicalLine);
    if (heredoc === null || readsShellFrom(logicalLine)) continue;
    const closing = closingLineOf(lines, index, heredoc);
    if (closing >= 0) index = closing + 1;
  }
  return kept.join('\n');
}

/**
 * Os comandos de uma linha do Bash, cada um como lista de palavras a partir do
 * programa, inclusive os que um shell executa de dentro de aspas (`bash -c`,
 * `zsh -c`, `heavy-run`, `eval`); texto entre aspas de outro comando e o corpo
 * de um heredoc com delimitador entre aspas não viram comando.
 */
export function commandsIn(text = '', depth = 0) {
  const commands = splitCommands(tokenize(withoutQuotedHeredocBodies(text)))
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

function invocation(words) {
  let index = 0;
  while (
    index < words.length &&
    (SHELL_KEYWORDS.has(words[index]) || PACKAGE_RUNNERS.has(words[index]))
  ) {
    index += 1;
  }
  return words.slice(index);
}

function nxTargetsFromFlags(args) {
  const targets = [];
  let collecting = false;
  for (const arg of args) {
    const [flag, inline] = arg.split('=');
    if (NX_TARGET_FLAGS.has(flag)) {
      collecting = true;
      if (inline !== undefined) targets.push(...inline.split(','));
    } else if (arg.startsWith('-')) {
      collecting = false;
    } else if (collecting) {
      targets.push(...arg.split(','));
    }
  }
  return targets;
}

function runsNxTarget(program, args, target) {
  if (program !== 'nx') return false;
  if (args[0] === target) return true;
  if (args.some((arg) => arg.split(':')[1] === target)) return true;
  return nxTargetsFromFlags(args).includes(target);
}

function isQuarkusHostTask(arg) {
  const task = arg.slice(arg.lastIndexOf(':') + 1).toLowerCase();
  return QUARKUS_HOST_TASKS.has(task);
}

function runsQuarkusOnHost(program, args) {
  if (program === 'quarkus') return args[0] === 'dev';
  const runsTasks = program === 'nx' || GRADLE_PROGRAMS.has(program);
  return runsTasks && args.some(isQuarkusHostTask);
}

function runsServerlessInvokeLocal(program, args) {
  const isServerless = program === 'serverless' || program === 'sls';
  return isServerless && args[0] === 'invoke' && args[1] === 'local';
}

function isRemovedOnExit(arg) {
  return arg === '--rm' || arg.startsWith('--rm=');
}

function runsDockerWithoutRm(program, args) {
  if (program !== 'docker') return false;
  const runs =
    args[0] === 'run' || (args[0] === 'container' && args[1] === 'run');
  return runs && !args.some(isRemovedOnExit);
}

const HOST_SERVER_CHECKS = [
  {
    id: 'nextDev',
    reason:
      '`next dev` sobe o painel no host; no ambiente local ele roda no Floci, por `pnpm nx dev backoffice`',
    matches: (program, args) => program === 'next' && args[0] === 'dev',
  },
  {
    id: 'nextStart',
    reason:
      '`next start` sobe o painel no host; fora do CI ele roda no Floci, por `pnpm nx dev backoffice`',
    matches: (program, args) => program === 'next' && args[0] === 'start',
  },
  {
    id: 'nxServe',
    reason:
      '`nx serve` (o alvo `serve`) sobe um serviço no host; as APIs rodam na Lambda do Floci (`pnpm nx deploy <projeto>`) e os workers, em container no Floci (`pnpm nx docker:run <projeto>`)',
    matches: (program, args) => runsNxTarget(program, args, 'serve'),
  },
  {
    id: 'nxStart',
    reason:
      'os alvos `start` e `serve-static` do painel sobem o Next no host; são do CI (o e2e no runner, sem Floci), e na máquina o painel sobe no Floci, por `pnpm nx dev backoffice`',
    matches: (program, args) =>
      runsNxTarget(program, args, 'start') ||
      runsNxTarget(program, args, 'serve-static'),
  },
  {
    id: 'invokeLocal',
    reason:
      '`serverless invoke local` (o alvo `invoke-local`) roda a função no host; ela roda na Lambda do Floci, por `pnpm nx deploy <projeto>`',
    matches: (program, args) =>
      runsNxTarget(program, args, 'invoke-local') ||
      runsServerlessInvokeLocal(program, args),
  },
  {
    id: 'quarkusHost',
    reason:
      '`quarkusDev`, `quarkusRun`, `quarkusRemoteDev` e `quarkus dev` sobem o Quarkus no host; a API roda na Lambda do Floci (`pnpm nx deploy <projeto>`) e o worker, em container no Floci (`pnpm nx docker:run <projeto>`)',
    matches: runsQuarkusOnHost,
  },
  {
    id: 'goRun',
    reason:
      '`go run ./cmd/...` sobe um serviço Go no host; ele roda na Lambda do Floci (`pnpm nx deploy <projeto>`) ou, sendo worker, em container no Floci (`pnpm nx docker:run <projeto>`)',
    matches: (program, args) =>
      program === 'go' &&
      args[0] === 'run' &&
      args.slice(1).some((arg) => arg.includes('cmd/')),
  },
  {
    id: 'javaJar',
    reason:
      '`java -jar` do `quarkus-run.jar` sobe a API no host; ela roda na Lambda do Floci, por `pnpm nx deploy <projeto>`',
    matches: (program, args) =>
      program === 'java' && args.some((arg) => arg.endsWith('quarkus-run.jar')),
  },
  {
    id: 'dockerRun',
    reason:
      '`docker run` sem `--rm` deixa um container no Docker do host; ali só roda a CLI de uso único, com `--rm`, e o worker sobe no Floci por `pnpm nx docker:run <projeto>`',
    matches: runsDockerWithoutRm,
  },
];

/**
 * @returns {{ id: string, reason: string } | null} o padrão de servidor no host
 * que o comando (lista de palavras a partir do programa) casa, ou null
 */
export function hostServerIn(words) {
  const [first, ...args] = invocation(words);
  if (first === undefined) return null;
  const program = path.basename(first);
  return (
    HOST_SERVER_CHECKS.find((check) => check.matches(program, args)) ?? null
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
    ['hostServer', commands.some((words) => hostServerIn(words) !== null)],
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
