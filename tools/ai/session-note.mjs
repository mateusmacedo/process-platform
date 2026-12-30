#!/usr/bin/env node
// Continuidade entre sessões (GH-226, rule `session-continuity`): grava o bloco
// de uma sessão na nota comum do projeto sem tocar no bloco das outras.
// Só Node, sem dependência.
import { execFileSync, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

import { isEntryPoint } from './check-cli.mjs';
import { systemGit } from './check-instructions.mjs';
import { createGitHub } from './github/gh.mjs';
import { markInProgress, statusDivergences } from './github/issue-progress.mjs';

const NOTE_FILE = path.join('.remember', 'remember.md');
const PREVIOUS_FILE = path.join('.remember', 'tmp', 'remember.previous.md');
const LOCK_FOLDER = path.join('.remember', 'tmp', 'session-note.lock');
const SESSION_HEADING = '# Sessão ';
const LEGACY_SESSION = 'anterior';
const SESSION_NAME = /^[a-z0-9][a-z0-9-]{0,30}$/;
const ISSUES_LINE = /^(?:- )?Issues em andamento:(.+)$/m;
const NO_ISSUES = /^nenhuma\.?$/i;
const ISSUE_NUMBER = /#(\d+)/g;
const ISSUE_BRANCH = /^branch refs\/heads\/[a-z]+\/GH-(\d+)-/gm;
const WRITTEN_PREFIX = 'Wrote handoff to: ';
const LOCK_ATTEMPTS = 50;
const LOCK_PAUSE_MS = 200;

// WHY: o roteiro abre a nota porque ela entra sozinha no começo de toda sessão
// do projeto: quem chega depois de uma troca de conta lê primeiro como retomar.
export const RESUME_GUIDE = [
  '# Nota de continuidade do projeto',
  '',
  'Um bloco por sessão de trabalho (`# Sessão <nome>`), gravado por `node tools/ai/session-note.mjs --session <nome>`. Rule `session-continuity`.',
  '',
  'Para retomar numa sessão nova (troca de conta, reinício ou limite de contexto):',
  '',
  '1. Saiba qual sessão você é: o mantenedor diz o nome na primeira mensagem.',
  '2. Leia o bloco da sua sessão inteiro e, por cima, o das outras.',
  '3. Confira o estado real antes de agir: `git status` e `git log` da worktree do bloco, a lista de agentes e as tarefas em segundo plano. Agente e tarefa da sessão anterior não existem mais.',
  '4. Siga pelo "Próximos passos" do bloco e regrave o bloco no primeiro marco.',
].join('\n');

export class SessionNoteError extends Error {}

/** Separa a nota nos blocos de cada sessão; o que veio antes do primeiro bloco e não é o roteiro fica como o bloco `anterior`. */
export function blocksOf(text) {
  const blocks = new Map();
  const leading = [];
  let current = null;
  for (const line of text.split('\n')) {
    if (line.startsWith(SESSION_HEADING)) {
      current = line.slice(SESSION_HEADING.length).trim();
      blocks.set(current, []);
    } else if (current === null) {
      leading.push(line);
    } else {
      blocks.get(current).push(line);
    }
  }
  const bodies = new Map();
  for (const [session, lines] of blocks) {
    bodies.set(session, lines.join('\n').trim());
  }
  const before = leading.join('\n').trim();
  if (before !== '' && before !== RESUME_GUIDE && !bodies.has(LEGACY_SESSION)) {
    bodies.set(LEGACY_SESSION, before);
  }
  return bodies;
}

/** A nota com o bloco da sessão trocado pelo corpo novo e os demais como estavam. */
export function withBlock({ text, session, body, writtenAt }) {
  if (!SESSION_NAME.test(session)) {
    throw new SessionNoteError(
      `nome de sessão inválido: "${session}" (use minúsculas, números e hífen)`,
    );
  }
  const trimmed = body.trim();
  if (trimmed === '') {
    throw new SessionNoteError('o bloco da sessão veio vazio');
  }
  const breaksBlocks = trimmed
    .split('\n')
    .some((line) => line.startsWith(SESSION_HEADING));
  if (breaksBlocks) {
    throw new SessionNoteError(
      `o bloco não pode ter linha começando com "${SESSION_HEADING}"`,
    );
  }
  const bodies = blocksOf(text);
  bodies.set(session, `Gravado em ${writtenAt}.\n\n${trimmed}`);
  const sessions = [...bodies.keys()].sort((a, b) => a.localeCompare(b));
  const parts = [RESUME_GUIDE];
  for (const name of sessions) {
    parts.push(`${SESSION_HEADING}${name}\n\n${bodies.get(name)}`);
  }
  return `${parts.join('\n\n')}\n`;
}

/** A raiz do checkout principal, onde a nota mora, mesmo chamado de uma worktree. */
export function mainCheckout(cwd = process.cwd()) {
  const commonDir = execFileSync(
    systemGit(),
    ['rev-parse', '--path-format=absolute', '--git-common-dir'],
    { cwd, encoding: 'utf8' },
  ).trim();
  return path.dirname(commonDir);
}

/** As issues da linha `Issues em andamento:` do bloco, ou `null` quando ela falta ou não diz nenhuma. */
export function declaredIssues(body) {
  const line = ISSUES_LINE.exec(body)?.[1].trim();
  if (line === undefined) return null;
  if (NO_ISSUES.test(line)) return [];
  const numbers = [...line.matchAll(ISSUE_NUMBER)].map((found) =>
    Number(found[1]),
  );
  return numbers.length === 0 ? null : numbers;
}

/** As issues das branches `tipo/GH-<n>-descricao` que têm worktree. */
export function worktreeIssues(root) {
  const listed = execFileSync(
    systemGit(),
    ['worktree', 'list', '--porcelain'],
    { cwd: root, encoding: 'utf8' },
  );
  return [...listed.matchAll(ISSUE_BRANCH)].map((found) => Number(found[1]));
}

function versionParts(folder) {
  return path
    .basename(folder)
    .split('.')
    .map((part) => Number.parseInt(part, 10) || 0);
}

function newerVersion(a, b) {
  const left = versionParts(a);
  const right = versionParts(b);
  for (let index = 0; index < Math.max(left.length, right.length); index++) {
    const difference = (right[index] ?? 0) - (left[index] ?? 0);
    if (difference !== 0) return difference;
  }
  return 0;
}

/** O gravador do plugin de notas na versão mais nova instalada, ou `null` sem o plugin. */
export function pluginWriter(
  configDir = process.env.CLAUDE_CONFIG_DIR ??
    path.join(os.homedir(), '.claude'),
) {
  const cache = path.join(configDir, 'plugins', 'cache');
  if (!fs.existsSync(cache)) return null;
  const found = [];
  for (const marketplace of fs.readdirSync(cache)) {
    const plugin = path.join(cache, marketplace, 'remember');
    if (!fs.existsSync(plugin)) continue;
    for (const version of fs.readdirSync(plugin)) {
      const script = path.join(plugin, version, 'scripts', 'write-handoff.sh');
      if (fs.existsSync(script)) found.push(script);
    }
  }
  found.sort((a, b) =>
    newerVersion(path.dirname(path.dirname(a)), path.dirname(path.dirname(b))),
  );
  return found[0] ?? null;
}

function pause(milliseconds) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, milliseconds);
}

// WHY: duas sessões gravam na mesma nota; a pasta criada de forma atômica é a
// trava entre a leitura e a gravação. Ela é estado do próprio processo, e
// soltar a trava é apagar a pasta (exceção da política de exclusão).
function locked({ root, attempts }, action) {
  const lock = path.join(root, LOCK_FOLDER);
  fs.mkdirSync(path.dirname(lock), { recursive: true });
  let held = false;
  for (let attempt = 0; attempt < attempts && !held; attempt++) {
    try {
      fs.mkdirSync(lock);
      held = true;
    } catch (error) {
      if (error.code !== 'EEXIST') throw error;
      pause(LOCK_PAUSE_MS);
    }
  }
  if (!held) {
    throw new SessionNoteError(`outra gravação segura a nota (${lock})`);
  }
  try {
    return action();
  } finally {
    fs.rmdirSync(lock);
  }
}

function writeThroughPlugin({ root, script, text }) {
  const result = spawnSync(script, [], {
    cwd: root,
    input: text,
    encoding: 'utf8',
  });
  const lastLine = (result.stdout ?? '').trim().split('\n').at(-1);
  const expected = path.join(root, NOTE_FILE);
  if (result.status !== 0 || lastLine !== `${WRITTEN_PREFIX}${expected}`) {
    throw new SessionNoteError(
      `o plugin de notas não gravou em ${expected}: ${lastLine || result.stderr}`,
    );
  }
}

/** Grava o bloco da sessão na nota comum e devolve o caminho da nota e as sessões que ela tem. */
export function saveBlock({
  root,
  session,
  body,
  writtenAt,
  script = pluginWriter(),
  lockAttempts = LOCK_ATTEMPTS,
}) {
  return locked({ root, attempts: lockAttempts }, () => {
    const file = path.join(root, NOTE_FILE);
    const current = fs.existsSync(file) ? fs.readFileSync(file, 'utf8') : '';
    const text = withBlock({ text: current, session, body, writtenAt });
    if (current !== '') {
      fs.writeFileSync(path.join(root, PREVIOUS_FILE), current);
    }
    if (script === null) {
      fs.writeFileSync(file, text);
    } else {
      writeThroughPlugin({ root, script, text });
    }
    return { file, sessions: [...blocksOf(text).keys()] };
  });
}

function writtenNow(now = new Date()) {
  const date = now.toLocaleDateString('sv-SE');
  const time = now.toLocaleTimeString('pt-BR', {
    hour: '2-digit',
    minute: '2-digit',
  });
  return `${date} ${time}`;
}

function sessionArgument(args) {
  const index = args.indexOf('--session');
  return index === -1 ? undefined : args[index + 1];
}

/**
 * WHY: a nota é regravada a cada marco, inclusive antes de existir branch; é o
 * ponto em que o Status da issue deixa de depender de alguém lembrar.
 */
function trackIssues({ body, root, now, track, issuesOf, log, logError }) {
  const declared = declaredIssues(body);
  if (declared === null) {
    logError(
      'session-note: a nota foi gravada, mas falta no bloco a linha "Issues em andamento: #<n>, #<n>" (ou "nenhuma")',
    );
  }
  const { changed, problems } = track({
    numbers: [...new Set([...(declared ?? []), ...issuesOf(root)])],
    now,
  });
  if (changed.length > 0) {
    const references = changed.map((number) => `#${number}`);
    log(`issues postas em andamento: ${references.join(', ')}`);
  }
  for (const problem of problems) {
    logError(`session-note: Status das issues: ${problem}`);
  }
  return declared !== null && problems.length === 0 ? 0 : 1;
}

/** Marca as issues em andamento e confere os dois Status de todas as abertas. */
export function trackOnGitHub(work, github = createGitHub()) {
  const { changed, problems } = markInProgress({ ...work, github });
  try {
    return { changed, problems: [...problems, ...statusDivergences(github)] };
  } catch (error) {
    return { changed, problems: [...problems, error.message] };
  }
}

export function main({
  args = process.argv.slice(2),
  readBody = () => fs.readFileSync(0, 'utf8'),
  root = mainCheckout(),
  script = pluginWriter(),
  now = new Date(),
  track = trackOnGitHub,
  issuesOf = worktreeIssues,
  log = console.log,
  logError = console.error,
} = {}) {
  const session = sessionArgument(args);
  if (session === undefined) {
    logError(
      'Uso: node tools/ai/session-note.mjs --session <nome> < bloco.md\n' +
        'Grava o bloco da sessão na nota comum (.remember/remember.md do checkout principal), sem tocar nos outros.',
    );
    return 2;
  }
  try {
    const body = readBody();
    const saved = saveBlock({
      root,
      session,
      body,
      writtenAt: writtenNow(now),
      script,
    });
    log(`bloco da sessão ${session} gravado em ${saved.file}`);
    log(`sessões na nota: ${saved.sessions.join(', ')}`);
    return trackIssues({ body, root, now, track, issuesOf, log, logError });
  } catch (error) {
    if (!(error instanceof SessionNoteError)) throw error;
    logError(`session-note: ${error.message}`);
    return 1;
  }
}

if (isEntryPoint(import.meta.url)) {
  process.exitCode = main();
}
