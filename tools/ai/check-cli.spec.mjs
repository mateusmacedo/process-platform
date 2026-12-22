import { pathToFileURL } from 'node:url';

import { afterEach, describe, expect, it, vi } from 'vitest';

import { isEntryPoint, report } from './check-cli.mjs';

afterEach(() => {
  vi.restoreAllMocks();
});

describe('report', () => {
  it('sem problema, conta os arquivos no stdout e devolve 0', () => {
    const log = vi.spyOn(console, 'log').mockImplementation(() => {});
    expect(report({ name: 'checagem', errors: [], scanned: 3 })).toBe(0);
    expect(log).toHaveBeenCalledWith('checagem: ok (3 arquivos conferidos)');
  });

  it('com problema, lista cada um no stderr e devolve 1', () => {
    const logError = vi.spyOn(console, 'error').mockImplementation(() => {});
    expect(report({ name: 'checagem', errors: ['a', 'b'], scanned: 3 })).toBe(
      1,
    );
    expect(logError.mock.calls).toEqual([
      ['checagem: 2 problema(s)\n'],
      ['- a'],
      ['- b'],
    ]);
  });
});

describe('isEntryPoint', () => {
  const moduleUrl = pathToFileURL('/repo/tools/ai/checagem.mjs').href;

  it.each([
    ['/repo/tools/ai/checagem.mjs', true],
    ['/repo/tools/ai/../ai/checagem.mjs', true],
    ['/repo/tools/ai/outra.mjs', false],
    ['', false],
  ])('com o script %s devolve %s', (script, expected) => {
    expect(isEntryPoint(moduleUrl, script)).toBe(expected);
  });

  it('usa o script do processo quando nenhum é informado', () => {
    expect(isEntryPoint(moduleUrl)).toBe(false);
  });
});
