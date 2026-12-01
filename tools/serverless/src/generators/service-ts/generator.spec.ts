// biome-ignore-all lint/suspicious/noTemplateCurlyInString: os specs comparam a sintaxe ${...} de variáveis do Serverless.
import {
  addDependenciesToPackageJson,
  addProjectConfiguration,
  formatFiles,
  readJson,
  readProjectConfiguration,
  type Tree,
} from '@nx/devkit';
import { createTreeWithEmptyWorkspace } from '@nx/devkit/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { parseServerlessManifest } from '../../core/serverless-manifest.js';
import { getObject, parseYamlObject } from '../../core/yaml.js';
import { serviceTsGenerator } from './generator.js';

// WHY: o formatador real depende do que o workspace tem instalado e escreve
// aviso quando falta; o que importa aqui é o gerador chamá-lo ou não. A
// instalação das dependências delega à implementação real e só os testes de
// tarefas pós-geração trocam o retorno, para não instalar pacote.
vi.mock('@nx/devkit', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@nx/devkit')>();
  return {
    ...actual,
    formatFiles: vi.fn(async () => undefined),
    addDependenciesToPackageJson: vi.fn(actual.addDependenciesToPackageJson),
  };
});

describe('serviceTsGenerator', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTreeWithEmptyWorkspace();
  });

  it('cria o projeto em apps/backend com tags e arquivos do tipo http', async () => {
    await serviceTsGenerator(tree, { name: 'orders-api', skipFormat: true });

    const project = readProjectConfiguration(tree, 'orders-api');
    expect(project).toMatchObject({
      root: 'apps/backend/orders-api',
      sourceRoot: 'apps/backend/orders-api/src',
      projectType: 'application',
      tags: ['type:app', 'stack:ts', 'platform:serverless'],
    });
    for (const file of [
      'serverless.yml',
      'package.json',
      'tsconfig.json',
      'tsconfig.app.json',
      'tsconfig.spec.json',
      'vitest.config.mts',
      'eslint.config.mjs',
      '.gitignore',
      'README.md',
      'src/core/hello.ts',
      'src/core/hello.spec.ts',
      'src/entrypoints/lambda.ts',
      'src/entrypoints/lambda.spec.ts',
      'src/entrypoints/logger.ts',
      'src/entrypoints/logger.spec.ts',
    ]) {
      expect(tree.exists(`apps/backend/orders-api/${file}`)).toBe(true);
    }
  });

  it('gera o serverless.yml com framework 4, stage local, Floci e SSM', async () => {
    await serviceTsGenerator(tree, { name: 'orders-api', skipFormat: true });

    const manifest = tree.read(
      'apps/backend/orders-api/serverless.yml',
      'utf-8',
    );
    expect(manifest).toContain("frameworkVersion: '4'");
    expect(manifest).toContain("stage: ${opt:stage, 'local'}");
    expect(manifest).toContain('runtime: nodejs24.x');
    expect(manifest).toContain('- serverless-localstack');
    expect(manifest).toContain(
      "${ssm:/playground/${sls:stage}/${aws:region}/orders-api/config/log-level, 'info'}",
    );
    expect(manifest).not.toMatch(/Owner|Product|canonicalTags/);
  });

  it('declara a retenção dos logs por stage, com 30 dias em prod', async () => {
    await serviceTsGenerator(tree, { name: 'orders-api', skipFormat: true });

    const manifest = parseYamlObject(
      tree.read('apps/backend/orders-api/serverless.yml', 'utf-8') ?? '',
    );
    expect(getObject(manifest, 'provider')).toMatchObject({
      logRetentionInDays: '${self:custom.logRetentionInDays.${sls:stage}, 7}',
    });
    expect(
      getObject(getObject(manifest, 'custom'), 'logRetentionInDays'),
    ).toEqual({ prod: 30 });
  });
  it('mantém o núcleo livre de tipos da Lambda e aponta o manifesto ao entrypoint', async () => {
    await serviceTsGenerator(tree, { name: 'orders-api', skipFormat: true });

    for (const type of ['http', 'sqs', 'scheduled'] as const) {
      const other = createTreeWithEmptyWorkspace();
      await serviceTsGenerator(other, { name: 'svc', type, skipFormat: true });
      const coreFiles = other
        .children('apps/backend/svc/src/core')
        .map((file) =>
          other.read(`apps/backend/svc/src/core/${file}`, 'utf-8'),
        );
      expect(coreFiles.length).toBeGreaterThan(0);
      for (const content of coreFiles) {
        expect(content).not.toContain('aws-lambda');
        expect(content).not.toContain('console.');
        expect(content).not.toContain('process.env');
      }
      expect(other.read('apps/backend/svc/serverless.yml', 'utf-8')).toContain(
        'handler: src/entrypoints/lambda.handler',
      );
    }
    expect(tree.exists('apps/backend/orders-api/src/handlers')).toBe(false);
  });

  it('usa Vitest e referencia o tsconfig da raiz pelo offset do projeto', async () => {
    await serviceTsGenerator(tree, {
      name: 'billing',
      directory: 'apps/backend/finance/billing',
      skipFormat: true,
    });

    const tsconfig = readJson(
      tree,
      'apps/backend/finance/billing/tsconfig.json',
    );
    expect(tsconfig.extends).toBe('../../../../tsconfig.base.json');
    expect(
      tree.read('apps/backend/finance/billing/vitest.config.mts', 'utf-8'),
    ).toContain("name: 'billing'");
    expect(
      tree.read('apps/backend/finance/billing/src/core/hello.spec.ts', 'utf-8'),
    ).toContain("from 'vitest'");
  });

  it.each([
    ['sqs', 'src/core/messages.ts', 'ReportBatchItemFailures'],
    ['scheduled', 'src/core/job.ts', "'rate(1 hour)'"],
  ] as const)('gera o template %s', async (type, handler, manifestSnippet) => {
    await serviceTsGenerator(tree, { name: 'svc', type, skipFormat: true });

    expect(tree.exists(`apps/backend/svc/${handler}`)).toBe(true);
    expect(tree.read('apps/backend/svc/serverless.yml', 'utf-8')).toContain(
      manifestSnippet,
    );
  });

  it('limita as retentativas e a idade do evento no template scheduled', async () => {
    await serviceTsGenerator(tree, {
      name: 'svc',
      type: 'scheduled',
      skipFormat: true,
    });

    const manifest = parseYamlObject(
      tree.read('apps/backend/svc/serverless.yml', 'utf-8') ?? '',
    );
    expect(
      getObject(getObject(manifest, 'functions'), 'handler'),
    ).toMatchObject({ maximumRetryAttempts: 1, maximumEventAge: 3600 });
  });

  it('trata o erro do handler http com 500 genérico e log', async () => {
    await serviceTsGenerator(tree, { name: 'svc', skipFormat: true });

    const handler =
      tree.read('apps/backend/svc/src/entrypoints/lambda.ts', 'utf-8') ?? '';
    expect(handler).toContain("log('error', 'unhandled_error'");
    expect(handler).toContain('statusCode: 500');
    expect(handler).not.toContain('error.message');
  });

  it('adiciona as dependências na raiz, salvo com skipPackageJson', async () => {
    await serviceTsGenerator(tree, { name: 'a', skipFormat: true });
    expect(readJson(tree, 'package.json').devDependencies).toMatchObject({
      serverless: '4.46.0',
      'serverless-localstack': '1.4.0',
      '@types/aws-lambda': expect.any(String),
    });

    const other = createTreeWithEmptyWorkspace();
    await serviceTsGenerator(other, {
      name: 'b',
      skipFormat: true,
      skipPackageJson: true,
    });
    expect(
      readJson(other, 'package.json').devDependencies ?? {},
    ).not.toHaveProperty('serverless');
  });

  it('aplica domínio e tags extras', async () => {
    await serviceTsGenerator(tree, {
      name: 'svc',
      domain: 'orders',
      tags: 'team:core, type:app',
      skipFormat: true,
    });

    expect(readProjectConfiguration(tree, 'svc').tags).toEqual([
      'type:app',
      'stack:ts',
      'platform:serverless',
      'scope:orders',
      'team:core',
    ]);
  });

  it('recusa nome inválido, projeto duplicado, diretório fora do workspace e runtime não Node', async () => {
    await expect(
      serviceTsGenerator(tree, { name: 'Orders_API', skipFormat: true }),
    ).rejects.toThrow(/kebab-case/);

    await serviceTsGenerator(tree, { name: 'svc', skipFormat: true });
    await expect(
      serviceTsGenerator(tree, { name: 'svc', skipFormat: true }),
    ).rejects.toThrow(/já existe/);

    await expect(
      serviceTsGenerator(tree, {
        name: 'out',
        directory: '../fora',
        skipFormat: true,
      }),
    ).rejects.toThrow(/relativo/);

    await expect(
      serviceTsGenerator(tree, {
        name: 'py',
        runtime: 'python3.12',
        skipFormat: true,
      }),
    ).rejects.toThrow(/nodejs/);
  });
  describe('fila do tipo sqs', () => {
    const manifestFor = async (queue?: 'external' | 'owned') => {
      const local = createTreeWithEmptyWorkspace();
      await serviceTsGenerator(local, {
        name: 'svc',
        type: 'sqs',
        skipFormat: true,
        ...(queue ? { queue } : {}),
      });
      return local.read('apps/backend/svc/serverless.yml', 'utf-8') ?? '';
    };

    it('lê ARN e URL do contrato SSM por padrão, sem criar a fila', async () => {
      const raw = await manifestFor();
      const manifest = parseServerlessManifest(raw);

      expect(manifest.parsed).not.toBeNull();
      expect(raw).toContain('queue: external');
      expect(raw).toContain(
        'arn: ${ssm:/playground/${sls:stage}/${aws:region}/svc/queue/arn}',
      );
      expect(raw).toContain(
        'QUEUE_URL: ${ssm:/playground/${sls:stage}/${aws:region}/svc/queue/url}',
      );
      expect(raw).not.toMatch(/resources:|AWS::SQS::Queue/);
    });

    it('cria fila e DLQ só com queue owned', async () => {
      const raw = await manifestFor('owned');
      const manifest = parseServerlessManifest(raw);

      expect(manifest.parsed?.resources).toBeDefined();
      expect(raw).toContain('queue: owned');
      expect(raw).toContain('Fn::GetAtt: [Queue, Arn]');
      expect(raw).toContain('Fn::GetAtt: [DeadLetterQueue, Arn]');
      expect(raw).not.toContain('/queue/arn');
    });

    it('lê o contrato de uma fila compartilhada com queueParam', async () => {
      const local = createTreeWithEmptyWorkspace();
      await serviceTsGenerator(local, {
        name: 'svc',
        type: 'sqs',
        queueParam: 'shared/sample-events-queue',
        skipFormat: true,
      });
      const raw = local.read('apps/backend/svc/serverless.yml', 'utf-8') ?? '';

      expect(raw).toContain(
        'arn: ${ssm:/playground/${sls:stage}/${aws:region}/shared/sample-events-queue/arn}',
      );
      expect(raw).toContain(
        'QUEUE_URL: ${ssm:/playground/${sls:stage}/${aws:region}/shared/sample-events-queue/url}',
      );
      expect(raw).not.toContain('/svc/queue/');
    });

    it.each([
      [{ type: 'sqs', queueParam: 'shared' }, /<domínio>\/<recurso>/],
      [{ type: 'sqs', queueParam: 'Shared/Fila' }, /<domínio>\/<recurso>/],
      [{ type: 'sqs', queueParam: 'a/b/c' }, /<domínio>\/<recurso>/],
      [
        { type: 'sqs', queue: 'owned', queueParam: 'shared/fila' },
        /queue external/,
      ],
      [{ type: 'http', queueParam: 'shared/fila' }, /queue external/],
    ] as const)('recusa queueParam em %o', async (options, message) => {
      await expect(
        serviceTsGenerator(tree, { name: 'svc', skipFormat: true, ...options }),
      ).rejects.toThrow(message);
    });

    it('recusa queue fora do tipo sqs e valor desconhecido', async () => {
      await expect(
        serviceTsGenerator(tree, {
          name: 'api',
          type: 'http',
          queue: 'owned',
          skipFormat: true,
        }),
      ).rejects.toThrow(/só se aplica ao tipo sqs/);
      await expect(
        serviceTsGenerator(tree, {
          name: 'fila',
          type: 'sqs',
          queue: 'shared' as 'owned',
          skipFormat: true,
        }),
      ).rejects.toThrow(/inválido para "queue"/);
    });
  });
});

describe('serviceTsGenerator: formatação e tarefas depois da geração', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTreeWithEmptyWorkspace();
    vi.clearAllMocks();
  });

  it('formata os arquivos gerados quando skipFormat não é informado', async () => {
    await serviceTsGenerator(tree, { name: 'a' });

    expect(formatFiles).toHaveBeenCalledWith(tree);
  });

  it('não formata com skipFormat', async () => {
    await serviceTsGenerator(tree, { name: 'a', skipFormat: true });

    expect(formatFiles).not.toHaveBeenCalled();
  });

  it('devolve a instalação das dependências como tarefa a rodar depois', async () => {
    const install = vi.fn();
    vi.mocked(addDependenciesToPackageJson).mockReturnValueOnce(install);

    const afterGenerate = await serviceTsGenerator(tree, {
      name: 'a',
      skipFormat: true,
    });
    expect(install).not.toHaveBeenCalled();

    await afterGenerate();

    expect(install).toHaveBeenCalledOnce();
  });

  it('não instala nada com skipPackageJson', async () => {
    const afterGenerate = await serviceTsGenerator(tree, {
      name: 'a',
      skipFormat: true,
      skipPackageJson: true,
    });

    await expect(afterGenerate()).resolves.toBeUndefined();
    expect(addDependenciesToPackageJson).not.toHaveBeenCalled();
  });
});

describe('serviceTsGenerator: diretório já ocupado', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTreeWithEmptyWorkspace();
  });

  it('recusa o diretório que já pertence a outro projeto', async () => {
    addProjectConfiguration(tree, 'legado', { root: 'apps/backend/novo' });

    await expect(
      serviceTsGenerator(tree, { name: 'novo', skipFormat: true }),
    ).rejects.toThrow(
      'O diretório "apps/backend/novo" já pertence ao projeto "legado".',
    );
  });

  it('recusa o diretório que já tem arquivos fora de um projeto', async () => {
    tree.write('apps/backend/novo/anotacoes.md', 'ficou aqui');

    await expect(
      serviceTsGenerator(tree, { name: 'novo', skipFormat: true }),
    ).rejects.toThrow(
      'O diretório "apps/backend/novo" já existe e não está vazio.',
    );
    expect(tree.exists('apps/backend/novo/serverless.yml')).toBe(false);
  });
});
