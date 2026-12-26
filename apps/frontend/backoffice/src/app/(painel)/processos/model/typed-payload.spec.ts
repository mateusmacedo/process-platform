import { type StructureField, structureFieldsOf } from './structure-fields';
import { STRUCTURED_ITEM } from './structured-payload-test-kit';
import {
  isPayloadComplete,
  payloadValues,
  type TypedPayload,
  type TypedValue,
  withChangedItem,
  withNewItem,
} from './typed-payload';

const FIELDS = structureFieldsOf(STRUCTURED_ITEM);

const group = (fields: TypedPayload): TypedValue => ({ kind: 'group', fields });

const items = (...values: readonly (TypedValue | undefined)[]): TypedValue => ({
  kind: 'items',
  items: values.map((value, index) => ({ key: index + 1, value })),
});

const valuesOf = (typed: TypedPayload) =>
  payloadValues({ fields: FIELDS, typed });

const isComplete = (typed: TypedPayload, fields = FIELDS) =>
  isPayloadComplete({ fields, typed });

/** Os campos do exemplo com o cliente obrigatório. */
const WITH_REQUIRED_CUSTOMER: readonly StructureField[] = FIELDS.map((field) =>
  field.name === 'cliente' ? { ...field, required: true } : field,
);

describe('payloadValues', () => {
  it('monta o objeto e as listas no tipo de cada campo', () => {
    const values = valuesOf({
      motivo: 'novo',
      cliente: group({
        nome: 'Ana',
        idade: '42',
        endereco: group({ cidade: 'Recife' }),
      }),
      canais: items('site', 'loja'),
      itens: items(
        group({ produto: 'Caixa', quantidade: '2.5' }),
        group({ produto: 'Fita' }),
      ),
    });

    expect(values).toEqual({
      motivo: 'novo',
      cliente: {
        nome: 'Ana',
        idade: 42,
        vip: false,
        endereco: { cidade: 'Recife' },
      },
      canais: ['site', 'loja'],
      itens: [{ produto: 'Caixa', quantidade: 2.5 }, { produto: 'Fita' }],
    });
  });

  it('deixa de fora o que está em branco, em todos os níveis', () => {
    const values = valuesOf({
      motivo: '',
      cliente: group({ nome: '', endereco: group({ cidade: '' }) }),
      canais: items('', undefined),
      itens: items(undefined, group({ produto: '' })),
    });

    expect(values).toEqual({});
  });

  it('leva o grupo em que só a caixa foi tocada, com o valor dela', () => {
    expect(valuesOf({ cliente: group({ vip: false }) })).toEqual({
      cliente: { vip: false },
    });
  });

  it('lê as linhas de uma lista de números e cada caixa de uma lista delas', () => {
    const fields = structureFieldsOf({
      id: 'x',
      structure: {
        type: 'object',
        properties: {
          notas: { type: 'array', items: { type: 'number' } },
          respostas: { type: 'array', items: { type: 'boolean' } },
        },
      },
    });

    const values = payloadValues({
      fields,
      typed: {
        notas: { kind: 'lines', lines: ['7', '', '9.5'] },
        respostas: items(true, undefined),
      },
    });

    expect(values).toEqual({ notas: [7, 9.5], respostas: [true, false] });
  });

  it('ignora o que foi digitado noutro tipo de campo com o mesmo nome', () => {
    const typed = { motivo: group({}), cliente: 'Ana', canais: 'site' };

    expect(valuesOf(typed)).toEqual({});
  });
});

describe('isPayloadComplete', () => {
  it('cobra o obrigatório da raiz', () => {
    expect(isComplete({})).toBe(false);
    expect(isComplete({ motivo: 'novo' })).toBe(true);
  });

  it('cobra o obrigatório de dentro do grupo opcional só depois de preenchido', () => {
    const typed = { motivo: 'novo', cliente: group({ idade: '42' }) };

    expect(isComplete(typed)).toBe(false);
    expect(
      isComplete({ ...typed, cliente: group({ idade: '42', nome: 'Ana' }) }),
    ).toBe(true);
    expect(isComplete({ ...typed, cliente: group({ idade: '' }) })).toBe(true);
  });

  it('cobra o obrigatório de dentro do grupo obrigatório ainda em branco', () => {
    const typed = { motivo: 'novo' };

    expect(isComplete(typed, WITH_REQUIRED_CUSTOMER)).toBe(false);
    expect(
      isComplete(
        { ...typed, cliente: group({ nome: 'Ana' }) },
        WITH_REQUIRED_CUSTOMER,
      ),
    ).toBe(true);
  });

  it('cobra o obrigatório de cada item preenchido da lista, e não do que ficou em branco', () => {
    const typed = {
      motivo: 'novo',
      canais: items('site'),
      itens: items(group({ quantidade: '2' }), undefined),
    };

    expect(isComplete(typed)).toBe(false);
    expect(
      isComplete({
        ...typed,
        itens: items(group({ produto: 'Fita' }), undefined),
      }),
    ).toBe(true);
  });
});

describe('itens de uma lista digitada', () => {
  it('dão a cada item novo uma identidade que os outros não têm', () => {
    const two = withNewItem(withNewItem([]));
    const withoutFirst = two.slice(1);

    expect(two.map(({ key }) => key)).toEqual([1, 2]);
    expect(withNewItem(withoutFirst).map(({ key }) => key)).toEqual([2, 3]);
  });

  it('muda só o item da mesma identidade', () => {
    const changed = { key: 2, value: 'loja' };

    expect(
      withChangedItem({
        items: [{ key: 1, value: 'site' }, { key: 2 }],
        changed,
      }),
    ).toEqual([{ key: 1, value: 'site' }, changed]);
  });
});
