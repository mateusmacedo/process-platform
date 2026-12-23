import { toField } from './task-contract-readers';

const FIELD = { id: 'f-1', label: 'Tipo', type: 'text', required: false };

describe('toField', () => {
  it('lê o nome na regra e a regra de exibição quando o serviço os envia', () => {
    const rule = { key: 'tipo', visibleWhen: 'formulario.x == 1' };

    expect(toField({ ...FIELD, ...rule })).toEqual({ ...FIELD, ...rule });
  });

  it('não os cria no campo sem regra nem com valor ilegível', () => {
    expect(toField(FIELD)).toEqual(FIELD);
    expect(toField({ ...FIELD, key: 1, visibleWhen: ' ' })).toEqual(FIELD);
  });
});
