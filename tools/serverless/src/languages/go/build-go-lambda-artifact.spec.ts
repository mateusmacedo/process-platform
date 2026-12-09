import {
  chmodSync,
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { logger } from '@nx/devkit';
import { afterEach, describe, expect, it, vi } from 'vitest';

import {
  LAMBDA_BINARY_NAME,
  LAMBDA_OUTPUT_DIR,
} from '../../shared/constants.js';
import {
  buildGoLambdaArtifact,
  goBuildArgs,
  normalizePackagePath,
  writeFileAtomic,
} from './build-go-lambda-artifact.js';

// NOTE: o go falso responde ao `version` e ao `build` (gravando o binário no
// `-o`), com o código de saída de cada um vindo do ambiente do teste.
const FAKE_GO = `#!/bin/sh
if [ "$1" = "version" ]; then exit "\${FAKE_GO_VERSION_EXIT:-0}"; fi
while [ "$#" -gt 0 ]; do
  if [ "$1" = "-o" ]; then printf 'binario' > "$2"; fi
  shift
done
exit "\${FAKE_GO_BUILD_EXIT:-0}"
`;

// NOTE: o go falso responde ao `version` e se mata com SIGTERM no build.
const FAKE_GO_KILLED_BY_SIGTERM = `#!/bin/sh
if [ "$1" = "version" ]; then exit 0; fi
kill -TERM $$
`;

const BUILD_OPTIONS = {
  architecture: 'arm64',
  trimpath: true,
  ldflags: '-s -w',
  tags: 'lambda.norpc',
};

function goProject(): string {
  const projectDir = mkdtempSync(join(tmpdir(), 'nx-serverless-go-project-'));
  writeFileSync(join(projectDir, 'go.mod'), 'module example\n');
  return projectDir;
}

function pathWithFakeGo(script: string = FAKE_GO): string {
  const binDir = mkdtempSync(join(tmpdir(), 'nx-serverless-fake-go-'));
  const goPath = join(binDir, 'go');
  writeFileSync(goPath, script);
  chmodSync(goPath, 0o755);
  return binDir;
}

// WHY: um diretório no lugar do `.tmp` faz o writeFileSync falhar (EISDIR), sem
// depender de disco cheio nem de permissão.
function blockTempFileWithDirectory(path: string): void {
  mkdirSync(`${path}.tmp`);
}

describe('goBuildArgs', () => {
  it('monta as flags de build reprodutível da Lambda', () => {
    expect(
      goBuildArgs(
        { trimpath: true, ldflags: '-s -w', tags: 'lambda.norpc' },
        '/p/.bin/bootstrap',
        undefined,
      ),
    ).toEqual([
      'build',
      '-buildvcs=false',
      '-trimpath',
      '-tags',
      'lambda.norpc',
      '-ldflags',
      '-s -w',
      '-o',
      '/p/.bin/bootstrap',
    ]);
  });

  it('omite -trimpath quando desligado e compila o pacote informado', () => {
    const args = goBuildArgs(
      { trimpath: false, ldflags: '', tags: 't' },
      'out',
      'cmd/api',
    );
    expect(args).not.toContain('-trimpath');
    expect(args.at(-1)).toBe('./cmd/api');
  });
});

describe('normalizePackagePath', () => {
  it('normaliza caminhos relativos válidos', () => {
    expect(normalizePackagePath(' cmd/api/ ')).toEqual({ path: 'cmd/api' });
    expect(normalizePackagePath('cmd/./api')).toEqual({ path: 'cmd/api' });
  });

  it.each(['', '.', '/abs', 'C:/x', 'cmd\\api', '../fora', 'cmd/..'])(
    'recusa "%s"',
    (value) => {
      expect(normalizePackagePath(value)).toHaveProperty('error');
    },
  );
});

describe('buildGoLambdaArtifact', () => {
  it('recusa arquitetura fora da lista antes de chamar o Go', () => {
    expect(
      buildGoLambdaArtifact({
        absProjectRoot: '/inexistente',
        architecture: 'x86_64',
        trimpath: true,
        ldflags: '-s -w',
        tags: 'lambda.norpc',
      }),
    ).toEqual({ success: false });
  });
});

describe('buildGoLambdaArtifact com o Go do PATH', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
  });

  it('falha quando não há go numa pasta confiável do PATH', () => {
    vi.stubEnv('PATH', mkdtempSync(join(tmpdir(), 'nx-serverless-empty-')));
    const error = vi.spyOn(logger, 'error').mockImplementation(() => undefined);

    const result = buildGoLambdaArtifact({
      absProjectRoot: goProject(),
      ...BUILD_OPTIONS,
    });

    expect(result).toEqual({ success: false });
    expect(error).toHaveBeenCalledWith(expect.stringContaining('PATH'));
  });

  it('falha quando o go version falha', () => {
    vi.stubEnv('PATH', pathWithFakeGo());
    vi.stubEnv('FAKE_GO_VERSION_EXIT', '1');
    vi.spyOn(logger, 'error').mockImplementation(() => undefined);

    const result = buildGoLambdaArtifact({
      absProjectRoot: goProject(),
      ...BUILD_OPTIONS,
    });

    expect(result).toEqual({ success: false });
  });

  it('falha com o código de saída quando o go build falha', () => {
    vi.stubEnv('PATH', pathWithFakeGo());
    vi.stubEnv('FAKE_GO_BUILD_EXIT', '2');
    const error = vi.spyOn(logger, 'error').mockImplementation(() => undefined);

    const result = buildGoLambdaArtifact({
      absProjectRoot: goProject(),
      ...BUILD_OPTIONS,
    });

    expect(result).toEqual({ success: false });
    expect(error).toHaveBeenCalledWith(
      expect.stringContaining('código de saída 2'),
    );
  });

  it('gera o zip com o binário quando o build passa', () => {
    vi.stubEnv('PATH', pathWithFakeGo());
    vi.spyOn(logger, 'info').mockImplementation(() => undefined);
    const projectDir = goProject();

    const result = buildGoLambdaArtifact({
      absProjectRoot: projectDir,
      ...BUILD_OPTIONS,
    });

    expect(result).toEqual({ success: true });
    expect(
      existsSync(
        join(projectDir, LAMBDA_OUTPUT_DIR, `${LAMBDA_BINARY_NAME}.zip`),
      ),
    ).toBe(true);
  });
});

describe('writeFileAtomic', () => {
  const tempDir = () => mkdtempSync(join(tmpdir(), 'nx-serverless-atomic-'));

  it('grava o conteúdo e não deixa o arquivo temporário para trás', () => {
    const path = join(tempDir(), 'bootstrap.zip');

    writeFileAtomic(path, Buffer.from('novo'));

    expect(readFileSync(path, 'utf-8')).toBe('novo');
    expect(existsSync(`${path}.tmp`)).toBe(false);
  });

  it('substitui o artefato anterior e repete sem erro', () => {
    const path = join(tempDir(), 'bootstrap.zip');
    writeFileSync(path, 'antigo');

    writeFileAtomic(path, Buffer.from('novo'));
    writeFileAtomic(path, Buffer.from('novo'));

    expect(readFileSync(path, 'utf-8')).toBe('novo');
  });

  it('mantém o artefato anterior quando a escrita falha', () => {
    const path = join(tempDir(), 'bootstrap.zip');
    writeFileSync(path, 'antigo');
    blockTempFileWithDirectory(path);

    expect(() => writeFileAtomic(path, Buffer.from('novo'))).toThrow();

    expect(readFileSync(path, 'utf-8')).toBe('antigo');
  });
});

describe('normalizePackagePath apontando para a raiz do projeto', () => {
  it.each(['./', './.'])('recusa "%s"', (value) => {
    expect(normalizePackagePath(value)).toEqual({
      error: `packagePath não pode apontar para a raiz do projeto, recebido "${value}".`,
    });
  });
});

describe('buildGoLambdaArtifact com projeto e packagePath', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
  });

  const buildWith = (
    options: { packagePath?: string; files?: Record<string, string> } = {},
  ) => {
    vi.stubEnv('PATH', pathWithFakeGo());
    vi.spyOn(logger, 'info').mockImplementation(() => undefined);
    const error = vi.spyOn(logger, 'error').mockImplementation(() => undefined);
    const projectDir = goProject();
    for (const [path, content] of Object.entries(options.files ?? {})) {
      mkdirSync(join(projectDir, path, '..'), { recursive: true });
      writeFileSync(join(projectDir, path), content);
    }
    const result = buildGoLambdaArtifact({
      absProjectRoot: projectDir,
      ...BUILD_OPTIONS,
      ...(options.packagePath === undefined
        ? {}
        : { packagePath: options.packagePath }),
    });
    return { result, error };
  };

  it('falha quando o projeto não tem go.mod', () => {
    vi.stubEnv('PATH', pathWithFakeGo());
    const error = vi.spyOn(logger, 'error').mockImplementation(() => undefined);
    const withoutGoMod = mkdtempSync(join(tmpdir(), 'nx-serverless-no-mod-'));

    const result = buildGoLambdaArtifact({
      absProjectRoot: withoutGoMod,
      ...BUILD_OPTIONS,
    });

    expect(result).toEqual({ success: false });
    expect(error).toHaveBeenCalledWith(
      `go.mod não encontrado em ${withoutGoMod}.`,
    );
  });

  it('recusa um packagePath inválido sem compilar', () => {
    const { result, error } = buildWith({ packagePath: '../fora' });

    expect(result).toEqual({ success: false });
    expect(error).toHaveBeenCalledWith(
      'packagePath não pode conter "..", recebido "../fora".',
    );
  });

  it('falha quando o diretório do packagePath não existe', () => {
    const { result, error } = buildWith({ packagePath: 'cmd/ausente' });

    expect(result).toEqual({ success: false });
    expect(error).toHaveBeenCalledWith(
      'Diretório de packagePath não encontrado: cmd/ausente.',
    );
  });

  it('falha quando o packagePath aponta para um arquivo', () => {
    const { result, error } = buildWith({
      packagePath: 'cmd/api',
      files: { 'cmd/api': 'package main\n' },
    });

    expect(result).toEqual({ success: false });
    expect(error).toHaveBeenCalledWith(
      'Diretório de packagePath não encontrado: cmd/api.',
    );
  });

  it('compila o pacote informado quando ele existe', () => {
    const { result, error } = buildWith({
      packagePath: 'cmd/api/',
      files: { 'cmd/api/main.go': 'package main\n' },
    });

    expect(result).toEqual({ success: true });
    expect(error).not.toHaveBeenCalled();
  });
});

describe('buildGoLambdaArtifact quando o go build é interrompido', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
  });

  it('informa o sinal que encerrou o processo', () => {
    vi.stubEnv('PATH', pathWithFakeGo(FAKE_GO_KILLED_BY_SIGTERM));
    const error = vi.spyOn(logger, 'error').mockImplementation(() => undefined);

    const result = buildGoLambdaArtifact({
      absProjectRoot: goProject(),
      ...BUILD_OPTIONS,
    });

    expect(result).toEqual({ success: false });
    expect(error).toHaveBeenCalledWith(
      'go build falhou (interrompido pelo sinal SIGTERM).',
    );
  });
});
