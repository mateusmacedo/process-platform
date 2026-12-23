import { describe, expect, it } from 'vitest';

import { toFieldCheckVerdict } from './field-check-contract';

describe('toFieldCheckVerdict', () => {
  it('lê a recusa com a mensagem', () => {
    const body = { result: 'refused', message: 'CNPJ não encontrado.' };

    expect(toFieldCheckVerdict(body)).toEqual(body);
  });

  it('lê o aceite sem mensagem', () => {
    expect(toFieldCheckVerdict({ result: 'accepted' })).toEqual({
      result: 'accepted',
      message: null,
    });
  });

  it('não lê o que sai do formato', () => {
    expect(toFieldCheckVerdict({ result: 'maybe' })).toBeNull();
    expect(toFieldCheckVerdict(null)).toBeNull();
  });
});
