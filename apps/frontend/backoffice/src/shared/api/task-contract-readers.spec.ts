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

describe('toField: grupo', () => {
  const group = { id: 'g', label: 'Sócios', type: 'group', required: true };

  it('lê os subcampos', () => {
    expect(toField({ ...group, fields: [FIELD] })?.fields).toEqual([
      toField(FIELD),
    ]);
  });

  it.each([
    ['sem subcampos', undefined],
    ['vazio', []],
    ['com subcampo de outro tipo', [{ ...FIELD, type: 'long-text' }]],
    ['com subcampo ilegível', [FIELD, { type: 'text' }]],
  ])('recusa o grupo %s', (_name, fields) => {
    expect(toField({ ...group, fields })).toBeNull();
  });
});

describe('toField: arquivo', () => {
  const field = { id: 'a1', label: 'Contrato', type: 'file', required: true };

  it('lê os tipos e o tamanho', () => {
    const file = { types: ['pdf'], maxBytes: 100 };
    expect(toField({ ...field, file })).toMatchObject({ file });
  });

  it('descarta o campo sem regras', () => {
    expect(toField(field)).toBeNull();
  });
});
