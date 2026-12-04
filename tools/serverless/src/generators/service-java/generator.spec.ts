// biome-ignore-all lint/suspicious/noTemplateCurlyInString: os specs comparam a sintaxe ${...} de variáveis do Serverless e do Gradle.
import {
  addDependenciesToPackageJson,
  formatFiles,
  readJson,
  readProjectConfiguration,
  type Tree,
} from '@nx/devkit';
import { createTreeWithEmptyWorkspace } from '@nx/devkit/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { parseServerlessManifest } from '../../core/serverless-manifest.js';
import { getObject, parseYamlObject } from '../../core/yaml.js';
import { biomeFormatTask } from '../shared/biome-format.js';
import { gradleTasks } from '../shared/gradle-tasks.js';
import { serviceJavaGenerator } from './generator.js';
import { serviceGradleInvocations } from './gradle-invocations.js';

// WHY: o formatador real depende do que o workspace tem instalado; o que
// importa aqui é o gerador chamá-lo ou não. A instalação das dependências
// delega à implementação real e só os testes de tarefas pós-geração trocam o
// retorno, para não instalar pacote.
vi.mock('@nx/devkit', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@nx/devkit')>();
  return {
    ...actual,
    formatFiles: vi.fn(async () => undefined),
    addDependenciesToPackageJson: vi.fn(actual.addDependenciesToPackageJson),
  };
});

// WHY: as execuções reais do Gradle têm spec próprio; aqui só importa quando o
// gerador as agenda e em que ordem elas rodam.
vi.mock('../shared/gradle-tasks.js', () => ({
  gradleTasks: vi.fn(() => vi.fn()),
}));

// WHY: o Biome real tem spec próprio; aqui só importa quando o gerador agenda a
// formatação e em que ordem ela roda.
vi.mock('../shared/biome-format.js', () => ({
  biomeFormatTask: vi.fn(() => vi.fn()),
}));

const SETTINGS = `rootProject.name = 'playground'

include ':existing-service'
project(':existing-service').projectDir =
    file('apps/backend/existing-service')
`;

const ROOT = 'apps/backend/access';
const APP_PACKAGE = `${ROOT}/src/main/java/dev/playground/access`;
const CORE_PACKAGE = `${ROOT}/core/src/main/java/dev/playground/access/core`;

function createTree(): Tree {
  const tree = createTreeWithEmptyWorkspace();
  tree.write('settings.gradle', SETTINGS);
  return tree;
}

describe('serviceJavaGenerator', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTree();
  });

  const generate = (
    options: Partial<Parameters<typeof serviceJavaGenerator>[1]> = {},
  ) =>
    serviceJavaGenerator(tree, {
      name: 'access',
      skipFormat: true,
      skipGradle: true,
      ...options,
    });

  const read = (path: string) => tree.read(path, 'utf-8') ?? '';

  it('cria a aplicação Quarkus e o núcleo em Java puro como dois projetos', async () => {
    await generate();

    expect(readProjectConfiguration(tree, 'access')).toMatchObject({
      root: ROOT,
      projectType: 'application',
      tags: ['type:app', 'stack:java', 'platform:serverless'],
    });
    expect(readProjectConfiguration(tree, 'access-core')).toMatchObject({
      root: `${ROOT}/core`,
      projectType: 'library',
      tags: ['type:lib', 'stack:java'],
    });
    for (const file of [
      `${ROOT}/build.gradle`,
      `${ROOT}/serverless.yml`,
      `${ROOT}/README.md`,
      `${ROOT}/.gitignore`,
      `${ROOT}/src/main/resources/application.properties`,
      `${APP_PACKAGE}/HelloResource.java`,
      `${APP_PACKAGE}/UseCases.java`,
      `${ROOT}/src/test/java/dev/playground/access/HelloResourceTest.java`,
      `${ROOT}/core/build.gradle`,
      `${CORE_PACKAGE}/SayHello.java`,
      `${CORE_PACKAGE}/HelloResponse.java`,
      `${ROOT}/core/src/test/java/dev/playground/access/core/SayHelloTest.java`,
    ]) {
      expect(tree.exists(file), file).toBe(true);
    }
  });

  it('mantém o Quarkus fora do núcleo', async () => {
    await generate();

    expect(read(`${ROOT}/core/build.gradle`)).not.toContain('quarkus');
    expect(read(`${CORE_PACKAGE}/SayHello.java`)).toContain(
      'package dev.playground.access.core;',
    );
    expect(read(`${CORE_PACKAGE}/SayHello.java`)).not.toContain('io.quarkus');
    expect(read(`${ROOT}/build.gradle`)).toContain(
      "implementation project(':access-core')",
    );
  });

  it('escolhe o adapter de runtime no build, com um lock por runtime', async () => {
    await generate();

    const build = read(`${ROOT}/build.gradle`);
    expect(build).toContain(
      "providers.gradleProperty('runtime').getOrElse('lambda')",
    );
    expect(build).toContain("lockFile = file('gradle-container.lockfile')");
    expect(build).toContain(
      "implementation 'io.quarkus:quarkus-amazon-lambda-http'",
    );
  });

  it('expõe a rota do serviço e o health no padrão dos outros serviços', async () => {
    await generate();

    expect(read(`${APP_PACKAGE}/HelloResource.java`)).toContain(
      '@Path("/access")',
    );
    const properties = read(
      `${ROOT}/src/main/resources/application.properties`,
    );
    expect(properties).toContain('quarkus.application.name=access');
    expect(properties).toContain('quarkus.http.port=${PORT:8080}');
    expect(properties).toContain('quarkus.smallrye-health.root-path=/health');
    expect(properties).toContain('quarkus.log.level=${LOG_LEVEL:INFO}');
  });

  it('testa com o servidor de eventos da Lambda numa porta livre', async () => {
    await generate();

    expect(read(`${ROOT}/src/main/resources/application.properties`)).toContain(
      '%test.quarkus.lambda.mock-event-server.test-port=0',
    );
  });

  it('gera um serverless.yml que o plugin reconhece como Java', async () => {
    await generate({ memorySize: 512, timeout: 20 });

    const raw = read(`${ROOT}/serverless.yml`);
    const manifest = parseServerlessManifest(raw);
    expect(manifest).toMatchObject({
      service: 'access',
      language: 'java',
      gradleProject: 'access',
    });

    const yaml = parseYamlObject(raw);
    expect(getObject(yaml, 'params')).toEqual({
      default: { lambdaRuntime: 'provided.al2023' },
      local: { lambdaRuntime: 'java21' },
    });
    expect(getObject(yaml, 'provider')).toMatchObject({
      runtime: '${param:lambdaRuntime}',
      stage: "${opt:stage, 'local'}",
      memorySize: 512,
      timeout: 20,
    });
    expect(raw).toContain(
      "${ssm:/playground/${sls:stage}/${aws:region}/access/config/log-level, 'info'}",
    );
    expect(raw).toContain('artifact: build/function.zip');
    expect(raw).toContain('path: /access');
  });

  it('inclui os dois projetos no settings.gradle sem mexer nos existentes', async () => {
    await generate();

    const settings = read('settings.gradle');
    expect(settings.startsWith(SETTINGS.trimEnd())).toBe(true);
    expect(settings).toContain(
      "include ':access'\nproject(':access').projectDir =\n    file('apps/backend/access')\n",
    );
    expect(settings).toContain(
      "include ':access-core'\nproject(':access-core').projectDir =\n    file('apps/backend/access/core')\n",
    );
  });

  it('tira os hífens do nome no pacote Java e aceita outro pacote base', async () => {
    await generate({ name: 'order-events', basePackage: 'com.acme' });

    const resource =
      'apps/backend/order-events/src/main/java/com/acme/orderevents/HelloResource.java';
    expect(read(resource)).toContain('package com.acme.orderevents;');
    expect(read(resource)).toContain(
      'import com.acme.orderevents.core.SayHello;',
    );
    expect(read(resource)).toContain('@Path("/order-events")');
  });

  it('respeita o diretório e as tags informados', async () => {
    await generate({
      directory: 'apps/backend/iam/access',
      domain: 'iam',
      tags: 'tier:1, tier:1',
    });

    expect(readProjectConfiguration(tree, 'access')).toMatchObject({
      root: 'apps/backend/iam/access',
      tags: [
        'type:app',
        'stack:java',
        'platform:serverless',
        'scope:iam',
        'tier:1',
      ],
    });
    expect(read('settings.gradle')).toContain(
      "file('apps/backend/iam/access/core')",
    );
  });

  it('adiciona o serverless e o serverless-localstack na raiz', async () => {
    await generate();

    const { devDependencies } = readJson(tree, 'package.json');
    expect(devDependencies.serverless).toBeDefined();
    expect(devDependencies['serverless-localstack']).toBeDefined();
  });

  it('recusa tipo diferente de http', async () => {
    await expect(generate({ type: 'sqs' })).rejects.toThrow(
      'Só existe o modelo http',
    );
    expect(tree.exists(ROOT)).toBe(false);
  });

  it('recusa nome que vira palavra reservada do Java', async () => {
    await expect(generate({ name: 'import' })).rejects.toThrow(
      'palavra reservada do Java',
    );
    expect(read('settings.gradle')).toBe(SETTINGS);
  });

  it('recusa serviço que já existe', async () => {
    await generate();

    await expect(generate()).rejects.toThrow('já existe');
  });

  it('recusa gerar sem o settings.gradle da raiz', async () => {
    tree.delete('settings.gradle');

    await expect(generate()).rejects.toThrow('settings.gradle da raiz');
  });
});

describe('serviceJavaGenerator: formatação e tarefas depois da geração', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTree();
    vi.clearAllMocks();
  });

  it('formata os arquivos gerados quando skipFormat não é informado', async () => {
    await serviceJavaGenerator(tree, { name: 'a', skipGradle: true });

    expect(formatFiles).toHaveBeenCalledWith(tree);
  });

  it('não formata com skipFormat', async () => {
    await serviceJavaGenerator(tree, {
      name: 'a',
      skipFormat: true,
      skipGradle: true,
    });

    expect(formatFiles).not.toHaveBeenCalled();
    expect(biomeFormatTask).not.toHaveBeenCalled();
  });

  it('formata com o Biome a pasta do serviço depois da instalação e do Gradle', async () => {
    const install = vi.fn();
    const gradle = vi.fn();
    const format = vi.fn();
    vi.mocked(addDependenciesToPackageJson).mockReturnValueOnce(install);
    vi.mocked(gradleTasks).mockReturnValueOnce(gradle);
    vi.mocked(biomeFormatTask).mockReturnValueOnce(format);

    const afterGenerate = await serviceJavaGenerator(tree, { name: 'a' });

    expect(biomeFormatTask).toHaveBeenCalledWith({
      workspaceRoot: tree.root,
      projectRoot: 'apps/backend/a',
    });
    expect(format).not.toHaveBeenCalled();

    await afterGenerate();

    expect(format).toHaveBeenCalledOnce();
    expect(gradle.mock.invocationCallOrder[0]).toBeLessThan(
      format.mock.invocationCallOrder[0],
    );
  });

  it('agenda o Gradle para o serviço e o roda depois da instalação', async () => {
    const install = vi.fn();
    const gradle = vi.fn();
    vi.mocked(addDependenciesToPackageJson).mockReturnValueOnce(install);
    vi.mocked(gradleTasks).mockReturnValueOnce(gradle);

    const afterGenerate = await serviceJavaGenerator(tree, {
      name: 'a',
      skipFormat: true,
    });

    expect(gradleTasks).toHaveBeenCalledWith({
      workspaceRoot: tree.root,
      projectName: 'a',
      invocations: serviceGradleInvocations('a'),
    });
    expect(install).not.toHaveBeenCalled();
    expect(gradle).not.toHaveBeenCalled();

    await afterGenerate();

    expect(install).toHaveBeenCalledOnce();
    expect(gradle).toHaveBeenCalledOnce();
    expect(install.mock.invocationCallOrder[0]).toBeLessThan(
      gradle.mock.invocationCallOrder[0],
    );
  });

  it('não agenda o Gradle com skipGradle e só instala as dependências', async () => {
    const install = vi.fn();
    vi.mocked(addDependenciesToPackageJson).mockReturnValueOnce(install);

    const afterGenerate = await serviceJavaGenerator(tree, {
      name: 'a',
      skipFormat: true,
      skipGradle: true,
    });
    await afterGenerate();

    expect(gradleTasks).not.toHaveBeenCalled();
    expect(install).toHaveBeenCalledOnce();
  });

  it('não instala nada com skipPackageJson e skipGradle', async () => {
    const afterGenerate = await serviceJavaGenerator(tree, {
      name: 'a',
      skipFormat: true,
      skipGradle: true,
      skipPackageJson: true,
    });

    await expect(afterGenerate()).resolves.toBeUndefined();
    expect(addDependenciesToPackageJson).not.toHaveBeenCalled();
  });
});
