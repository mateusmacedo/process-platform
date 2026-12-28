import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { hasSignInText } from './sign-in-errors';

const CONTRACT = resolve(
  import.meta.dirname,
  '../../../../../backend/backoffice-bff/openapi/openapi.yaml',
);

function contractCodes(): readonly string[] {
  const contract = readFileSync(CONTRACT, 'utf8');
  const block = /\n {4}AuthErrorCode:\n(?: {6}.*\n)+/.exec(contract)?.[0] ?? '';
  return [...block.matchAll(/^ {6}- (\w+)$/gm)].map(([, code]) => code);
}

describe('textos de entrar e de senha', () => {
  it('há um para cada código do contrato', () => {
    const codes = contractCodes();

    expect(codes).toContain('invalid_credentials');
    expect(codes.filter((code) => !hasSignInText(code))).toEqual([]);
  });
});
