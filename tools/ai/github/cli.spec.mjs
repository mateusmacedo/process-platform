import { mkdtempSync, readFileSync, symlinkSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { afterEach, describe, expect, it, vi } from 'vitest';

import {
  defaultDeps,
  isMain,
  isPositiveInteger,
  lintHeader,
  parseCli,
  printableLines,
  readInputFile,
} from './cli.mjs';

afterEach(() => {
  vi.unstubAllEnvs();
  vi.restoreAllMocks();
});

describe('lintHeader', () => {
  it('não devolve erro quando o commitlint aceita', () => {
    expect(lintHeader('chore(ci): add x', () => ({ status: 0 }))).toEqual([]);
  });

  it('devolve cada problema do commitlint, sem o resumo', () => {
    const output = [
      '⧗   input: x',
      '✖   subject may not be empty [subject-empty]',
      '✖   type may not be empty [type-empty]',
      '',
      '✖   found 2 problems, 0 warnings',
    ].join('\n');
    expect(
      lintHeader('x', () => ({ status: 1, stdout: output, stderr: '' })),
    ).toEqual([
      'subject may not be empty [subject-empty]',
      'type may not be empty [type-empty]',
    ]);
  });

  it('devolve a saída inteira quando o commitlint falha sem problema listado', () => {
    expect(
      lintHeader('x', () => ({
        status: 1,
        stdout: '',
        stderr: 'config quebrada\n',
      })),
    ).toEqual(['config quebrada']);
  });
});

describe('parseCli', () => {
  it('devolve os valores ou o erro de uso', () => {
    const options = { pr: { type: 'string' } };
    expect(parseCli(['--pr', '3'], options).values).toEqual({ pr: '3' });
    expect(parseCli(['--outra'], options).usageError).toContain('--outra');
  });
});

describe('isPositiveInteger', () => {
  it('aceita só inteiros positivos em texto', () => {
    expect(isPositiveInteger('21')).toBe(true);
    expect(isPositiveInteger('0')).toBe(false);
    expect(isPositiveInteger('2a')).toBe(false);
    expect(isPositiveInteger(undefined)).toBe(false);
  });
});

describe('isMain', () => {
  it('reconhece o módulo executado pelo node', () => {
    expect(isMain(import.meta.url)).toBe(false);
  });
});

describe('defaultDeps', () => {
  it('escreve o resumo do job só quando há GITHUB_STEP_SUMMARY', () => {
    const file = join(
      mkdtempSync(join(tmpdir(), 'github-summary-')),
      'summary.md',
    );
    const deps = defaultDeps();
    deps.summary('sem destino');
    vi.stubEnv('GITHUB_STEP_SUMMARY', file);
    deps.summary('linha');
    expect(readFileSync(file, 'utf8')).toBe('linha\n');
  });

  it('escreve no stdout e no stderr', () => {
    const log = vi.spyOn(console, 'log').mockImplementation(() => {});
    const error = vi.spyOn(console, 'error').mockImplementation(() => {});
    const deps = defaultDeps();
    deps.log('a');
    deps.error('b');
    expect(log).toHaveBeenCalledWith('a');
    expect(error).toHaveBeenCalledWith('b');
    expect(deps.readFile(new URL(import.meta.url).pathname)).toContain(
      'defaultDeps',
    );
  });
});

describe('printableLines', () => {
  it('separa as linhas e escapa os caracteres de controle', () => {
    expect(printableLines('a\nb')).toEqual(['a', 'b']);
    expect(printableLines('x\ry\u001b[31m')).toEqual(['x\\u000dy\\u001b[31m']);
    expect(printableLines(42)).toEqual(['42']);
  });

  it('escreve cada linha em separado no stdout e no stderr', () => {
    const log = vi.spyOn(console, 'log').mockImplementation(() => {});
    const error = vi.spyOn(console, 'error').mockImplementation(() => {});
    const deps = defaultDeps();
    deps.log('a\nb');
    deps.error('c\rd');
    expect(log.mock.calls).toEqual([['a'], ['b']]);
    expect(error.mock.calls).toEqual([['c\\u000dd']]);
  });
});

describe('readInputFile', () => {
  it('lê arquivo do diretório temporário e do repositório', () => {
    const file = join(mkdtempSync(join(tmpdir(), 'github-corpo-')), 'corpo.md');
    writeFileSync(file, '## Contexto\n');
    expect(readInputFile(file)).toBe('## Contexto\n');
    expect(readInputFile(new URL(import.meta.url).pathname)).toContain(
      'readInputFile',
    );
  });

  it('recusa caminho com .. e arquivo fora do repositório e do temporário', () => {
    expect(() => readInputFile('../segredo.md')).toThrow('caminho recusado');
    expect(() => readInputFile(undefined)).toThrow('caminho recusado');
    const link = join(mkdtempSync(join(tmpdir(), 'github-link-')), 'fora');
    symlinkSync(process.execPath, link);
    expect(() => readInputFile(link)).toThrow(
      'o arquivo precisa estar no repositório',
    );
  });
});
