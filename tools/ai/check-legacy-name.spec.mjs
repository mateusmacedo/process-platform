import { spawnSync } from 'node:child_process';
import {
  mkdirSync,
  mkdtempSync,
  renameSync,
  symlinkSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';

import { describe, expect, it, vi } from 'vitest';

import { envWithoutRepositoryVars } from './check-instructions.mjs';
import {
  checkLegacyName,
  LEGACY_NAME,
  linesWithLegacyName,
  runCli,
} from './check-legacy-name.mjs';

const CAPITALIZED = `${LEGACY_NAME[0].toUpperCase()}${LEGACY_NAME.slice(1)}`;
const TEMPLATE = `mateusmacedo/${LEGACY_NAME}`;
const ORIGIN = `Nasceu do template [\`${TEMPLATE}\`](https://github.com/${TEMPLATE}).`;

function git(root, ...args) {
  spawnSync('git', args, { cwd: root, env: envWithoutRepositoryVars('git') });
}

function newFolder() {
  return mkdtempSync(join(tmpdir(), 'check-legacy-name-'));
}

function newRepo(files) {
  const root = newFolder();
  git(root, 'init', '-q');
  for (const [file, content] of Object.entries(files)) {
    mkdirSync(dirname(join(root, file)), { recursive: true });
    writeFileSync(join(root, file), content);
  }
  return root;
}

describe('linesWithLegacyName', () => {
  it.each([
    [`package dev.${LEGACY_NAME}.board;`],
    [`name = "${LEGACY_NAME}-local"`],
    [`Namespace: "${CAPITALIZED}"`],
    [`${LEGACY_NAME.toUpperCase()}_STAGE=local`],
  ])('acusa %s', (line) => {
    expect(linesWithLegacyName('a.txt', `ok\n${line}\n`)).toEqual([2]);
  });

  it('aceita a referência de origem no arquivo que conta a origem', () => {
    expect(linesWithLegacyName('README.md', ORIGIN)).toEqual([]);
  });

  it('recusa a referência de origem em outro arquivo', () => {
    expect(linesWithLegacyName('docs/outro.md', ORIGIN)).toEqual([1]);
  });

  it.each([
    [`${ORIGIN} O ${LEGACY_NAME} tem um painel.`],
    [`ghcr.io/${TEMPLATE}/board:1`],
    [`\`${TEMPLATE}-web\``],
    [`git@github.com:${TEMPLATE}.git`],
  ])('no arquivo de origem, recusa %s', (line) => {
    expect(linesWithLegacyName('README.md', line)).toEqual([1]);
  });
});

describe('checkLegacyName', () => {
  it('passa quando só a origem cita o nome', () => {
    const root = newRepo({ 'README.md': ORIGIN, 'a.ts': 'export {};' });
    expect(checkLegacyName({ root })).toEqual({ errors: [], scanned: 2 });
  });

  it('acusa o caminho e a linha', () => {
    const file = `dev/${LEGACY_NAME}/A.java`;
    const root = newRepo({ [file]: `class A {}\n// ${LEGACY_NAME}` });
    const { errors } = checkLegacyName({ root });
    expect(errors).toHaveLength(2);
    expect(errors[0]).toContain(`${file}: o caminho`);
    expect(errors[1]).toContain(`${file}:2: `);
  });

  it('confere o destino do link simbólico, e não o conteúdo apontado', () => {
    const outside = newRepo({ 'fora.txt': LEGACY_NAME });
    const root = newRepo({ 'a.txt': 'ok' });
    symlinkSync(join(outside, 'fora.txt'), join(root, 'limpo'));
    symlinkSync(`../${LEGACY_NAME}`, join(root, 'antigo'));
    const { errors } = checkLegacyName({ root });
    expect(errors).toHaveLength(1);
    expect(errors[0]).toContain('antigo:1: ');
  });

  it('aceita o arquivo versionado que sumiu do disco', () => {
    const root = newRepo({ 'a.txt': LEGACY_NAME });
    git(root, 'add', 'a.txt');
    renameSync(join(root, 'a.txt'), join(newFolder(), 'a.txt'));
    expect(checkLegacyName({ root }).errors).toEqual([]);
  });

  it('devolve o erro quando não consegue listar os arquivos', () => {
    const { errors, scanned } = checkLegacyName({ root: tmpdir(), git: null });
    expect(errors).toHaveLength(1);
    expect(scanned).toBe(0);
  });
});

describe('runCli', () => {
  it('sai com 0 e conta os arquivos', () => {
    const log = vi.fn();
    expect(runCli({ root: newRepo({ 'a.txt': 'ok' }), log })).toBe(0);
    expect(log).toHaveBeenCalledWith(
      'check-legacy-name: ok (1 arquivos conferidos)',
    );
  });

  it('sai com 1 e lista cada problema', () => {
    const logError = vi.fn();
    const root = newRepo({ 'a.txt': LEGACY_NAME });
    expect(runCli({ root, logError })).toBe(1);
    expect(logError).toHaveBeenCalledTimes(2);
  });
});
