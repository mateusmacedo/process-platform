// biome-ignore-all lint/suspicious/noTemplateCurlyInString: os specs comparam a sintaxe ${...} do Dockerfile.
import { readJson, readProjectConfiguration, type Tree } from '@nx/devkit';
import { createTreeWithEmptyWorkspace } from '@nx/devkit/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { biomeFormatTask } from '../shared/biome-format.js';
import { workerTargets } from '../shared/container-targets.js';
import { serviceGoGenerator } from './generator.js';
import { goModTidyTask } from './go-mod-tidy.js';

// WHY: o formatador real depende do que o workspace tem instalado; aqui só
// importa o que o gerador escreve na árvore.
vi.mock('@nx/devkit', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@nx/devkit')>();
  return { ...actual, formatFiles: vi.fn(async () => undefined) };
});

// WHY: o `go mod tidy` e o Biome reais têm spec próprio; aqui só importa
// quando o gerador os agenda.
vi.mock('./go-mod-tidy.js', () => ({
  goModTidyTask: vi.fn(() => vi.fn()),
}));

vi.mock('../shared/biome-format.js', () => ({
  biomeFormatTask: vi.fn(() => vi.fn()),
}));

const ROOT = 'apps/backend/jobs';

describe('serviceGoGenerator: tipo worker', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTreeWithEmptyWorkspace();
  });

  const generate = (
    options: Partial<Parameters<typeof serviceGoGenerator>[1]> = {},
  ) =>
    serviceGoGenerator(tree, {
      name: 'jobs',
      type: 'worker',
      skipFormat: true,
      skipGoModTidy: true,
      ...options,
    });

  const read = (path: string) => tree.read(`${ROOT}/${path}`, 'utf-8') ?? '';

  it('cria o serviço só de container, sem serverless.yml nem os arquivos da Lambda', async () => {
    await generate();

    expect(readProjectConfiguration(tree, 'jobs')).toMatchObject({
      root: ROOT,
      projectType: 'application',
      tags: ['type:app', 'stack:go', 'platform:serverless'],
    });
    for (const file of [
      'go.mod',
      '.gitignore',
      'README.md',
      'Dockerfile',
      'scripts/container-env.sh',
      'cmd/jobs/main.go',
      'cmd/jobs/config.go',
      'cmd/jobs/config_test.go',
      'cmd/jobs/runtime.go',
      'cmd/jobs/runtime_test.go',
      'cmd/jobs/worker.go',
      'internal/core/task.go',
      'internal/core/task_test.go',
    ]) {
      expect(tree.exists(`${ROOT}/${file}`), file).toBe(true);
    }
    for (const file of ['serverless.yml', 'cmd/jobs/lambda.go']) {
      expect(tree.exists(`${ROOT}/${file}`), file).toBe(false);
    }
    expect(read('.gitignore')).toBe('.bin/\n');
  });

  it('declara o módulo sem dependência da Lambda', async () => {
    await generate({ modulePath: 'github.com/acme/jobs', goVersion: '1.27' });

    expect(read('go.mod')).toBe('module github.com/acme/jobs\n\ngo 1.27\n');
  });

  it('declara teste, lint e build Go e os alvos da imagem', async () => {
    await generate();

    const { targets } = readProjectConfiguration(tree, 'jobs');
    expect(targets?.test).toMatchObject({
      executor: 'nx:run-commands',
      cache: true,
      options: { cwd: ROOT, command: 'go test -race -cover ./...' },
    });
    expect(targets?.lint).toMatchObject({
      cache: true,
      options: {
        cwd: ROOT,
        command: 'bash ../../../tools/go-fmt-check.sh && go vet ./...',
      },
    });
    expect(targets?.lint?.inputs).toContain(
      '{workspaceRoot}/tools/go-fmt-check.sh',
    );
    expect(targets?.build).toMatchObject({
      cache: true,
      outputs: ['{projectRoot}/.bin'],
      options: {
        cwd: ROOT,
        command:
          'go build -trimpath -buildvcs=false -ldflags "-s -w" -o .bin/jobs ./cmd/jobs',
        env: { CGO_ENABLED: '0' },
      },
    });
    expect(targets?.build?.inputs).toContain('!{projectRoot}/**/*_test.go');
    for (const [name, target] of Object.entries(workerTargets())) {
      expect(targets?.[name], name).toEqual(target);
    }
  });

  it('constrói a imagem distroless com as bases fixadas por digest e usuário numérico', async () => {
    await generate();

    const dockerfile = read('Dockerfile');
    expect(dockerfile).toMatch(
      /FROM --platform=\$BUILDPLATFORM golang:1\.26-alpine@sha256:[a-f0-9]{64} AS build/,
    );
    expect(dockerfile).toMatch(
      /FROM gcr\.io\/distroless\/static-debian12:nonroot@sha256:[a-f0-9]{64}/,
    );
    for (const snippet of [
      `COPY ${ROOT}/go.* ./`,
      `COPY ${ROOT}/cmd ./cmd`,
      `COPY ${ROOT}/internal ./internal`,
      'CGO_ENABLED=0 GOOS="${TARGETOS}" GOARCH="${TARGETARCH}"',
      '-o /out/jobs ./cmd/jobs',
      'USER 65532:65532',
      'ENTRYPOINT ["/jobs"]',
    ]) {
      expect(dockerfile).toContain(snippet);
    }
    expect(dockerfile).not.toMatch(/^HEALTHCHECK/m);
  });

  it('valida a configuração num ponto só, para no SIGTERM e checa a saúde pelo próprio binário', async () => {
    await generate();

    expect(read('cmd/jobs/main.go')).toContain(
      'os.Exit(run(context.Background(), os.Args[1:], os.LookupEnv, os.Stdout))',
    );
    const runtime = read('cmd/jobs/runtime.go');
    for (const snippet of [
      'signal.NotifyContext(ctx, os.Interrupt, syscall.SIGTERM)',
      'const healthCommand = "health"',
      'mux.HandleFunc("GET /health", health)',
      'context.WithoutCancel(ctx)',
      'cfg, err := loadConfig(lookup)',
    ]) {
      expect(runtime).toContain(snippet);
    }
    expect(read('cmd/jobs/config.go')).toContain('errors.Join(');
    expect(read('cmd/jobs/runtime.go')).not.toContain('os.Getenv');
  });

  it('mantém o núcleo sem runtime nem leitura de ambiente', async () => {
    await generate();

    const core = read('internal/core/task.go');
    for (const forbidden of ['net/http', '"os"', 'log/slog', 'aws']) {
      expect(core).not.toContain(forbidden);
    }
  });

  it('lê do SSM do Floci na rede local as variáveis do docker:run', async () => {
    await generate();

    const script = read('scripts/container-env.sh');
    expect(script).toContain('AWS_ENDPOINT_URL=http://floci:4566');
    expect(script).toContain('rede playground-floci');
  });

  it('não instala o Serverless Framework na raiz e agenda o go mod tidy e a formatação', async () => {
    const callback = await generate({
      skipFormat: false,
      skipGoModTidy: false,
    });
    await callback();

    expect(
      readJson(tree, 'package.json').devDependencies ?? {},
    ).not.toHaveProperty('serverless');
    expect(goModTidyTask).toHaveBeenCalledWith(expect.stringContaining(ROOT));
    expect(biomeFormatTask).toHaveBeenCalledWith(
      expect.objectContaining({ projectRoot: ROOT }),
    );
  });
});
