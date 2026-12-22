import {
  addProjectConfiguration,
  formatFiles,
  readProjectConfiguration,
  type Tree,
} from '@nx/devkit';
import { createTreeWithEmptyWorkspace } from '@nx/devkit/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { biomeFormatTask } from '../shared/biome-format.js';
import { gradleTasks } from '../shared/gradle-tasks.js';
import { libJavaGenerator } from './generator.js';
import { libGradleInvocations } from './gradle-invocations.js';

// WHY: o formatador real depende do que o workspace tem instalado; o que
// importa aqui é o gerador chamá-lo ou não.
vi.mock('@nx/devkit', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@nx/devkit')>();
  return { ...actual, formatFiles: vi.fn(async () => undefined) };
});

// WHY: as execuções reais do Gradle têm spec próprio; aqui só importa se o
// gerador as agenda e com quais comandos.
vi.mock('../shared/gradle-tasks.js', () => ({
  gradleTasks: vi.fn(() => vi.fn()),
}));

// WHY: o Biome real tem spec próprio; aqui só importa quando o gerador agenda a
// formatação e em que ordem ela roda.
vi.mock('../shared/biome-format.js', () => ({
  biomeFormatTask: vi.fn(() => vi.fn()),
}));

const SETTINGS = `rootProject.name = 'process-platform'

include ':access'
project(':access').projectDir =
    file('apps/backend/access')
`;

const ROOT = 'packages/rest-errors';
const MAIN_PACKAGE = `${ROOT}/src/main/java/dev/processplatform/rest/errors`;
const TEST_PACKAGE = `${ROOT}/src/test/java/dev/processplatform/rest/errors`;

describe('libJavaGenerator', () => {
  let tree: Tree;

  beforeEach(() => {
    vi.clearAllMocks();
    tree = createTreeWithEmptyWorkspace();
    tree.write('settings.gradle', SETTINGS);
  });

  const generate = (
    options: Partial<Parameters<typeof libJavaGenerator>[1]> = {},
  ) =>
    libJavaGenerator(tree, {
      name: 'rest-errors',
      skipFormat: true,
      skipGradle: true,
      ...options,
    });

  const read = (path: string) => tree.read(path, 'utf-8') ?? '';

  it('cria a lib em packages como projeto compartilhado de Java', async () => {
    await generate();

    expect(readProjectConfiguration(tree, 'rest-errors')).toMatchObject({
      root: ROOT,
      projectType: 'library',
      tags: ['type:lib', 'scope:shared', 'stack:java'],
    });
    for (const file of [
      `${ROOT}/build.gradle`,
      `${ROOT}/README.md`,
      `${ROOT}/.gitignore`,
      `${MAIN_PACKAGE}/Greeter.java`,
      `${TEST_PACKAGE}/GreeterTest.java`,
    ]) {
      expect(tree.exists(file), file).toBe(true);
    }
  });

  it('transforma cada palavra do nome num segmento do pacote Java', async () => {
    await generate();

    expect(read(`${MAIN_PACKAGE}/Greeter.java`)).toContain(
      'package dev.processplatform.rest.errors;',
    );
    expect(read(`${MAIN_PACKAGE}/Greeter.java`)).toContain(
      '"Olá de rest-errors"',
    );
    expect(read(`${TEST_PACKAGE}/GreeterTest.java`)).toContain(
      'package dev.processplatform.rest.errors;',
    );
  });

  it('aceita outro pacote base', async () => {
    await generate({ basePackage: 'com.acme' });

    expect(
      read(`${ROOT}/src/main/java/com/acme/rest/errors/Greeter.java`),
    ).toContain('package com.acme.rest.errors;');
  });

  it('inclui a lib no settings.gradle sem mexer nos projetos existentes', async () => {
    await generate();

    expect(read('settings.gradle')).toBe(
      `${SETTINGS}include ':rest-errors'\nproject(':rest-errors').projectDir =\n    file('packages/rest-errors')\n`,
    );
  });

  it('deixa fora do git a saída do Gradle e da IDE', async () => {
    await generate();

    expect(read(`${ROOT}/.gitignore`).split('\n')).toEqual(
      expect.arrayContaining(['build/', 'bin/']),
    );
  });

  it('ensina no README a usar a lib e aponta o ADR pela raiz', async () => {
    await generate();

    const readme = read(`${ROOT}/README.md`);
    expect(readme).toContain("implementation project(':rest-errors')");
    expect(readme).toContain(
      '(../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)',
    );
  });

  it('recusa nome que não vira pacote Java', async () => {
    await expect(generate({ name: 'rest-2fa' })).rejects.toThrow(
      'Nome de lib inválido "rest-2fa"',
    );
    expect(read('settings.gradle')).toBe(SETTINGS);
  });

  it('recusa nome de projeto que já existe', async () => {
    addProjectConfiguration(tree, 'rest-errors', {
      root: 'apps/backend/rest-errors',
    });

    await expect(generate()).rejects.toThrow(
      'O projeto "rest-errors" já existe em apps/backend/rest-errors.',
    );
  });

  it('formata os arquivos, a menos que skipFormat peça o contrário', async () => {
    await generate({ skipFormat: false });

    expect(formatFiles).toHaveBeenCalledOnce();

    vi.mocked(formatFiles).mockClear();
    tree = createTreeWithEmptyWorkspace();
    tree.write('settings.gradle', SETTINGS);
    await generate();

    expect(formatFiles).not.toHaveBeenCalled();
  });

  it('agenda o Spotless e o lock da lib para depois da geração', async () => {
    const gradle = vi.fn();
    vi.mocked(gradleTasks).mockReturnValueOnce(gradle);

    const afterGenerate = await generate({ skipGradle: false });

    expect(gradleTasks).toHaveBeenCalledWith({
      workspaceRoot: tree.root,
      projectName: 'rest-errors',
      invocations: libGradleInvocations('rest-errors'),
    });
    expect(gradle).not.toHaveBeenCalled();

    await afterGenerate();

    expect(gradle).toHaveBeenCalledOnce();
  });

  it('não roda o Gradle com skipGradle', async () => {
    const afterGenerate = await generate();

    await afterGenerate();

    expect(gradleTasks).not.toHaveBeenCalled();
  });

  it('formata com o Biome a pasta da lib depois do Gradle', async () => {
    const gradle = vi.fn();
    const format = vi.fn();
    vi.mocked(gradleTasks).mockReturnValueOnce(gradle);
    vi.mocked(biomeFormatTask).mockReturnValueOnce(format);

    const afterGenerate = await generate({
      skipFormat: false,
      skipGradle: false,
    });

    expect(biomeFormatTask).toHaveBeenCalledWith({
      workspaceRoot: tree.root,
      projectRoot: ROOT,
    });
    expect(format).not.toHaveBeenCalled();

    await afterGenerate();

    expect(format).toHaveBeenCalledOnce();
    expect(gradle.mock.invocationCallOrder[0]).toBeLessThan(
      format.mock.invocationCallOrder[0],
    );
  });

  it('não formata com o Biome com skipFormat', async () => {
    const afterGenerate = await generate();

    await afterGenerate();

    expect(biomeFormatTask).not.toHaveBeenCalled();
  });
});
