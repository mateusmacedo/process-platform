#!/usr/bin/env node
// Garantia da rule `floci-only` (ADR 0050): nenhum alvo do Nx, script ou guia do
// repositório sobe servidor no host. Só Node, sem dependência: roda no
// `pnpm lint` e no CI.
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { envWithoutRepositoryVars, systemGit } from './check-instructions.mjs';
import { commandsIn, hostServerIn } from './hooks/bash-guard.mjs';

const ROOT = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  '../..',
);

const MAX_BUFFER = 64 * 1024 * 1024;
const NX_JSON_NAMES = new Set(['project.json', 'package.json', 'nx.json']);
const CODE_EXTENSIONS = new Set(['.mjs', '.cjs', '.js', '.ts', '.mts']);
const SHELL_FENCE_LANGUAGES = new Set(['', 'bash', 'sh', 'zsh', 'shell']);
const QUOTES = new Set(["'", '"']);
const WHITESPACE = /\s/;
const PROMPT = /^\s*\$\s+/;
const FENCE_CHARS = new Set(['`', '~']);
const MIN_FENCE_LENGTH = 3;
const LANGUAGE = /^[\w-]*/;
const TEMPLATE_SUFFIX = '__tmpl__';
const CODE_COMMENT = /^\s*(\/\/|\/\*|\*)/;
const JSON_TARGET_KEY = /^\s*"([^"]+)"\s*:\s*\{/;
const STRING_LITERAL =
  /'((?:[^'\\]|\\.)*)'|"((?:[^"\\]|\\.)*)"|`((?:[^`\\]|\\.)*)`/g;

// WHY: as ADRs e os planos registram o que já rodou no host, e as skills do Nx
// (`.github/skills`, e as de `.agents/skills` que não são `skill-*`) são geradas
// pelo `nx configure-ai-agents`.
const EXCLUDED_PATHS = [
  /^docs\/adr\//,
  /^plans\//,
  /^\.github\/skills\//,
  /^\.agents\/skills\/(?!skill-)/,
];

// WHY: a checagem e o hook trazem por escrito os padrões que recusam.
const SELF_FILES = new Set([
  'tools/ai/check-floci-only.mjs',
  'tools/ai/hooks/bash-guard.mjs',
]);

// WHY: o esboço do contrato de container (camada L6, ainda não executado) abre
// o container com `docker run -d` e o remove no `trap`, só durante o teste. O
// `--rm` apagaria o container antes do `docker inspect` do código de saída,
// feito depois do `docker stop`. O `playwright.config.mts` do e2e só chama o
// `backoffice:start` quando roda no CI, onde o runner não é a máquina de
// desenvolvimento.
const EXCEPTIONS = [
  {
    file: '.agents/skills/skill-evolutionary-architecture/references/fitness-functions.md',
    id: 'dockerRun',
  },
  {
    file: 'apps/frontend/backoffice-e2e/playwright.config.mts',
    id: 'nxStart',
  },
];

function withoutShellComment(line) {
  let quote = null;
  for (let index = 0; index < line.length; index += 1) {
    const char = line[index];
    if (char === '\\' && quote !== "'") {
      index += 1;
    } else if (quote !== null) {
      if (char === quote) quote = null;
    } else if (QUOTES.has(char)) {
      quote = char;
    } else if (
      char === '#' &&
      (index === 0 || WHITESPACE.test(line[index - 1]))
    ) {
      return line.slice(0, index);
    }
  }
  return line;
}

function shellEntry(line, index) {
  const text = withoutShellComment(line).replace(PROMPT, '');
  return { number: index + 1, text };
}

function logicalLines(entries) {
  const logical = [];
  let open = null;
  for (const { number, text } of entries) {
    const line =
      open === null
        ? { number, text }
        : { number: open.number, text: open.text + text };
    if (line.text.endsWith('\\')) {
      open = { number: line.number, text: `${line.text.slice(0, -1)} ` };
    } else {
      logical.push(line);
      open = null;
    }
  }
  if (open !== null) logical.push(open);
  return logical;
}

function findingsAt(line, wordLists) {
  const patterns = new Set(
    wordLists
      .map((words) => hostServerIn(words))
      .filter((pattern) => pattern !== null),
  );
  return [...patterns].map((pattern) => ({ line, pattern }));
}

function scanShellEntries(entries) {
  return logicalLines(entries).flatMap(({ number, text }) =>
    findingsAt(number, commandsIn(text)),
  );
}

function scanShell(text) {
  return scanShellEntries(
    text.split('\n').map((line, index) => shellEntry(line, index)),
  );
}

function parseFence(line) {
  const trimmed = line.trimStart();
  const char = trimmed[0];
  if (!FENCE_CHARS.has(char)) return null;
  let length = 0;
  while (trimmed[length] === char) length += 1;
  if (length < MIN_FENCE_LENGTH) return null;
  const info = trimmed.slice(length).trim();
  return { char, length, info, language: LANGUAGE.exec(info)[0].toLowerCase() };
}

function closesFence(fence, open) {
  return (
    fence !== null &&
    fence.info === '' &&
    fence.char === open.char &&
    fence.length >= open.length
  );
}

function shellBlocks(text) {
  const blocks = [];
  let open = null;
  for (const [index, line] of text.split('\n').entries()) {
    const fence = parseFence(line);
    if (open === null) {
      if (fence !== null) {
        const isShell = SHELL_FENCE_LANGUAGES.has(fence.language);
        open = { char: fence.char, length: fence.length, isShell, entries: [] };
      }
    } else if (closesFence(fence, open)) {
      if (open.isShell) blocks.push(open.entries);
      open = null;
    } else if (open.isShell) {
      open.entries.push(shellEntry(line, index));
    }
  }
  if (open?.isShell) blocks.push(open.entries);
  return blocks;
}

function scanMarkdown(text) {
  return shellBlocks(text).flatMap((entries) => scanShellEntries(entries));
}

function literalsIn(line) {
  return [...line.matchAll(STRING_LITERAL)].map((match) =>
    (match[1] ?? match[2] ?? match[3]).replaceAll(/\\(.)/g, '$1'),
  );
}

function scanCode(text) {
  return text.split('\n').flatMap((line, index) => {
    if (CODE_COMMENT.test(line)) return [];
    const commands = literalsIn(line).flatMap((literal) => commandsIn(literal));
    return findingsAt(index + 1, commands);
  });
}

function scanJson(text) {
  return text.split('\n').flatMap((line, index) => {
    const literals = literalsIn(line);
    const key = JSON_TARGET_KEY.exec(line)?.[1];
    const targetDefinitions = key === undefined ? [] : [['nx', key]];
    const targetReferences = literals.map((literal) => ['nx', 'run', literal]);
    const commands = literals.flatMap((literal) => commandsIn(literal));
    return findingsAt(index + 1, [
      ...targetDefinitions,
      ...targetReferences,
      ...commands,
    ]);
  });
}

const SCANNERS = {
  json: scanJson,
  shell: scanShell,
  code: scanCode,
  markdown: scanMarkdown,
};

function isScriptLocation(file) {
  const folders = path.posix.dirname(file).split('/');
  if (folders[0] === 'tools' || folders[0] === 'infra') return true;
  return folders[0] === 'apps' && folders.includes('scripts');
}

function isPlaywrightConfig(base) {
  return base.startsWith('playwright.config.');
}

/**
 * @returns {'json' | 'shell' | 'code' | 'markdown' | null} o tipo de leitura que
 * a checagem faz do arquivo versionado, ou null quando ela não o lê
 */
export function kindOf(file) {
  if (EXCLUDED_PATHS.some((pattern) => pattern.test(file))) return null;
  if (SELF_FILES.has(file)) return null;
  const generated = file.endsWith(TEMPLATE_SUFFIX)
    ? file.slice(0, -TEMPLATE_SUFFIX.length)
    : file;
  const base = path.posix.basename(generated);
  if (NX_JSON_NAMES.has(base)) return 'json';
  const extension = path.posix.extname(generated);
  if (extension === '.md') return 'markdown';
  const isScript = isScriptLocation(generated) || isPlaywrightConfig(base);
  if (base.includes('.spec.') || !isScript) return null;
  if (extension === '.sh') return 'shell';
  return CODE_EXTENSIONS.has(extension) ? 'code' : null;
}

/**
 * @returns {{ line: number, pattern: { id: string, reason: string } }[]} os
 * comandos de servidor no host do texto, na ordem das linhas
 */
export function scanText(kind, text) {
  return SCANNERS[kind](text);
}

function byPath(left, right) {
  return left < right ? -1 : 1;
}

function listFiles(root, git) {
  if (!git) return { error: 'git não encontrado nas pastas do sistema' };
  const result = spawnSync(
    git,
    ['ls-files', '--cached', '--others', '--exclude-standard', '-z'],
    {
      cwd: root,
      encoding: 'utf8',
      maxBuffer: MAX_BUFFER,
      env: envWithoutRepositoryVars(git),
    },
  );
  if (result.status !== 0) {
    return { error: `git ls-files falhou (código ${result.status})` };
  }
  const files = [...new Set(result.stdout.split('\0'))].filter(Boolean);
  if (files.length === 0) {
    return { error: 'git ls-files não listou nenhum arquivo' };
  }
  return { files: files.toSorted(byPath) };
}

function readText(root, file) {
  const full = path.join(root, file);
  const stat = fs.lstatSync(full, { throwIfNoEntry: false });
  return stat?.isFile() ? fs.readFileSync(full, 'utf8') : null;
}

function isExcepted(file, pattern) {
  return EXCEPTIONS.some(
    (exception) => exception.file === file && exception.id === pattern.id,
  );
}

function problemsIn(root, file, kind) {
  const text = readText(root, file);
  if (text === null) return { scanned: 0, errors: [] };
  const errors = scanText(kind, text)
    .filter(({ pattern }) => !isExcepted(file, pattern))
    .map(
      ({ line, pattern }) =>
        `${file}:${line}: ${pattern.reason} (rule floci-only)`,
    );
  return { scanned: 1, errors };
}

// WHY: lista os arquivos novos, além dos versionados, para a rodada local
// enxergar o que ainda não entrou num commit; `--exclude-standard` mantém de
// fora o que o git ignora, como as worktrees internas e o `node_modules`.
export function checkFlociOnly({ root, git = systemGit() }) {
  const listed = listFiles(path.resolve(root), git);
  if (listed.error !== undefined) return { errors: [listed.error], scanned: 0 };
  const errors = [];
  let scanned = 0;
  for (const file of listed.files) {
    const kind = kindOf(file);
    if (kind === null) continue;
    const result = problemsIn(path.resolve(root), file, kind);
    scanned += result.scanned;
    errors.push(...result.errors);
  }
  return { errors, scanned };
}

// Imprime o relatório e devolve o código de saída; quem sai do processo é a
// entrada de linha de comando, abaixo.
export function runCli({
  root,
  git,
  log = console.log,
  logError = console.error,
}) {
  const { errors, scanned } = checkFlociOnly({ root, git });
  if (errors.length > 0) {
    logError(`check-floci-only: ${errors.length} problema(s)\n`);
    for (const error of errors) logError(`- ${error}`);
    return 1;
  }
  log(`check-floci-only: ok (${scanned} arquivos conferidos)`);
  return 0;
}

const isEntryPoint =
  process.argv[1] !== undefined &&
  path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);

if (isEntryPoint) {
  const code = runCli({ root: ROOT });
  if (code !== 0) process.exit(code);
}
