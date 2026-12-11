// biome-ignore-all lint/suspicious/noTemplateCurlyInString: os specs comparam a sintaxe ${...} do Quarkus e do Dockerfile.
import {
  addProjectConfiguration,
  readJson,
  readProjectConfiguration,
  type Tree,
} from '@nx/devkit';
import { createTreeWithEmptyWorkspace } from '@nx/devkit/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { gradleTasks } from '../shared/gradle-tasks.js';
import { serviceJavaGenerator } from './generator.js';
import { componentGradleInvocations } from './gradle-invocations.js';

// WHY: o formatador real depende do que o workspace tem instalado; aqui só
// importa o que o gerador escreve na árvore.
vi.mock('@nx/devkit', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@nx/devkit')>();
  return { ...actual, formatFiles: vi.fn(async () => undefined) };
});

// WHY: as execuções reais do Gradle têm spec próprio; aqui só importa quais o
// gerador agenda.
vi.mock('../shared/gradle-tasks.js', () => ({
  gradleTasks: vi.fn(() => vi.fn()),
}));

const SETTINGS = `rootProject.name = 'playground'

include ':existing-service'
project(':existing-service').projectDir =
    file('apps/backend/existing-service')
`;

function createTree(): Tree {
  const tree = createTreeWithEmptyWorkspace();
  tree.write('settings.gradle', SETTINGS);
  return tree;
}

const WORKER_ROOT = 'apps/backend/run/worker';
const WORKER_PACKAGE = `${WORKER_ROOT}/src/main/java/dev/playground/run/worker`;
const WORKER_TESTS = `${WORKER_ROOT}/src/test/java/dev/playground/run/worker`;

describe('serviceJavaGenerator: tipo worker', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTree();
    addProjectConfiguration(tree, 'run-core', {
      root: 'apps/backend/run/core',
      projectType: 'library',
    });
  });

  const generate = (
    options: Partial<Parameters<typeof serviceJavaGenerator>[1]> = {},
  ) =>
    serviceJavaGenerator(tree, {
      name: 'run-worker',
      type: 'worker',
      service: 'run',
      skipFormat: true,
      skipGradle: true,
      ...options,
    });

  const read = (path: string) => tree.read(path, 'utf-8') ?? '';

  it('cria a aplicação de container dentro da pasta do serviço, sem núcleo próprio nem serverless.yml', async () => {
    await generate();

    expect(readProjectConfiguration(tree, 'run-worker')).toMatchObject({
      root: WORKER_ROOT,
      projectType: 'application',
      tags: ['type:app', 'stack:java', 'platform:serverless'],
    });
    expect(tree.exists(`${WORKER_ROOT}/core`)).toBe(false);
    expect(tree.exists(`${WORKER_ROOT}/serverless.yml`)).toBe(false);
    for (const file of [
      `${WORKER_ROOT}/build.gradle`,
      `${WORKER_ROOT}/Dockerfile`,
      `${WORKER_ROOT}/README.md`,
      `${WORKER_ROOT}/.gitignore`,
      `${WORKER_ROOT}/scripts/container-env.sh`,
      `${WORKER_ROOT}/src/main/resources/application.properties`,
      `${WORKER_PACKAGE}/config/WorkerLifecycle.java`,
      `${WORKER_TESTS}/config/WorkerLifecycleTest.java`,
      `${WORKER_TESTS}/config/WorkerHealthTest.java`,
    ]) {
      expect(tree.exists(file), file).toBe(true);
    }
    expect(read(`${WORKER_PACKAGE}/config/WorkerLifecycle.java`)).toContain(
      'package dev.playground.run.worker.config;',
    );
  });

  it('usa o núcleo do serviço sem extensão de Lambda', async () => {
    await generate();

    const build = read(`${WORKER_ROOT}/build.gradle`);
    expect(build).toContain("implementation project(':run-core')");
    expect(build).toContain("'io.quarkus:quarkus-smallrye-health'");
    expect(build).not.toContain('amazon-lambda');
    expect(build).not.toContain("gradleProperty('runtime')");
    expect(read('settings.gradle')).toBe(`${SETTINGS}include ':run-worker'
project(':run-worker').projectDir =
    file('apps/backend/run/worker')
`);
  });

  it('declara os targets da imagem com o contexto na raiz e o docker:run na rede local', async () => {
    await generate();

    const { targets } = readProjectConfiguration(tree, 'run-worker');
    expect(targets?.['docker:build']).toEqual({
      executor: 'nx:run-commands',
      dependsOn: [],
      options: {
        cwd: '{workspaceRoot}',
        command:
          'bash tools/container/image.sh build {projectName} {projectRoot}/Dockerfile',
      },
    });
    expect(targets?.['docker:run']).toMatchObject({
      dependsOn: ['docker:build'],
      options: {
        command:
          'bash tools/container/image.sh run {projectName} --network playground-floci --env-from {projectRoot}/scripts/container-env.sh',
      },
    });
    expect(targets?.['docker:push-floci']).toMatchObject({
      cache: false,
      dependsOn: ['docker:build'],
      options: {
        command: 'bash tools/container/image.sh push-floci {projectName}',
      },
    });
  });

  it('constrói o jar no Gradle da imagem e roda sem root, com as bases fixadas por digest', async () => {
    await generate();

    const dockerfile = read(`${WORKER_ROOT}/Dockerfile`);
    expect(dockerfile).toContain(
      './gradlew :run-worker:quarkusBuild --no-daemon',
    );
    expect(dockerfile).toContain(
      `COPY --from=build /workspace/${WORKER_ROOT}/build/quarkus-app/quarkus-run.jar`,
    );
    expect(dockerfile).toContain('USER 10001:10001');
    expect(dockerfile).toContain('exec java ${JAVA_OPTS}');
    expect(dockerfile).not.toContain('HEALTHCHECK');
    const bases = dockerfile
      .split('\n')
      .filter((line) => line.startsWith('FROM '));
    expect(bases).toHaveLength(2);
    for (const base of bases) {
      expect(base).toMatch(/@sha256:[0-9a-f]{64}/);
    }
  });

  it('segue o contrato de container na configuração e no script do docker:run', async () => {
    await generate();

    const properties = read(
      `${WORKER_ROOT}/src/main/resources/application.properties`,
    );
    expect(properties).toContain('quarkus.application.name=run-worker');
    expect(properties).toContain('quarkus.http.port=${PORT:8080}');
    expect(properties).toContain('quarkus.smallrye-health.root-path=/health');
    expect(properties).toContain('quarkus.shutdown.timeout=');
    expect(properties).toContain('key-overrides=timestamp=time');
    const env = read(`${WORKER_ROOT}/scripts/container-env.sh`);
    expect(env).toContain('AWS_ENDPOINT_URL=http://floci:4566');
    expect(env).toContain('rede playground-floci');
  });

  it('não adiciona o Serverless na raiz, porque o worker não é Lambda', async () => {
    await generate();

    const { devDependencies = {} } = readJson(tree, 'package.json');
    expect(devDependencies.serverless).toBeUndefined();
    expect(devDependencies['serverless-localstack']).toBeUndefined();
  });

  it('aceita outro diretório', async () => {
    await generate({ directory: 'apps/backend/run-engine' });

    expect(readProjectConfiguration(tree, 'run-worker').root).toBe(
      'apps/backend/run-engine',
    );
    expect(tree.exists('apps/backend/run-engine/Dockerfile')).toBe(true);
  });

  it('recusa sem o serviço, com nome de outro serviço, sem o núcleo ou com contrato de stream', async () => {
    await expect(generate({ service: undefined })).rejects.toThrow(
      'O tipo worker pede a opção "service"',
    );
    await expect(generate({ name: 'board-worker' })).rejects.toThrow(
      'precisa começar por "run-"',
    );
    await expect(
      generate({ name: 'task-worker', service: 'task' }),
    ).rejects.toThrow('O núcleo "task-core" não existe');
    await expect(generate({ streamParam: 'run/table' })).rejects.toThrow(
      'só se aplica ao tipo dynamodb-stream',
    );
    expect(read('settings.gradle')).toBe(SETTINGS);
  });

  it('agenda o Gradle só para o worker', async () => {
    const callback = await generate({ skipGradle: false });

    expect(gradleTasks).toHaveBeenCalledWith({
      workspaceRoot: tree.root,
      projectName: 'run-worker',
      invocations: componentGradleInvocations('run-worker'),
    });
    expect(callback).toBeTypeOf('function');
  });
});
