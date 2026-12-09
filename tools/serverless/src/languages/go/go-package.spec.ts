import { describe, expect, it } from 'vitest';

import { normalizeGoPackage } from './go-package.js';

// WHY: uma regex com tempo quadrático leva minutos nesta entrada, e o teste
// estouraria o limite de tempo.
const MANY_SLASHES = '/'.repeat(200_000);

describe('normalizeGoPackage', () => {
  it.each([
    ['cmd/api', 'cmd/api'],
    ['./cmd/api', 'cmd/api'],
    ['cmd/api/', 'cmd/api'],
    ['  ./cmd/api///  ', 'cmd/api'],
    ['./', ''],
    ['.', '.'],
    ['././cmd/api', './cmd/api'],
  ])('transforma %j em %j', (value, expected) => {
    expect(normalizeGoPackage(value)).toBe(expected);
  });

  it('termina logo com milhares de barras, no fim ou no meio do texto', () => {
    expect(normalizeGoPackage(`cmd/api${MANY_SLASHES}`)).toBe('cmd/api');
    expect(normalizeGoPackage(`cmd${MANY_SLASHES}api`)).toBe(
      `cmd${MANY_SLASHES}api`,
    );
  });
});
