import { validateValues } from './field-validation';
import { fieldId, MAX_ROW_TEXT, type StepField } from './fields';
import { readGroup } from './group-rows';

const PARTNERS: StepField = {
  id: 'g',
  key: 'socios',
  label: 'Sócios',
  type: 'group',
  required: true,
  fields: [
    { id: 's1', key: 'nome', label: 'Nome', type: 'text', required: true },
    { id: 's2', key: 'cota', label: 'Cota', type: 'number', required: false },
    {
      id: 's3',
      key: 'assina',
      label: 'Assina',
      type: 'checkbox',
      required: false,
    },
  ],
};

describe('linhas de um grupo', () => {
  it('envia pelo id do subcampo, sem as linhas em branco, com número como número', () => {
    const check = validateValues({
      fields: [PARTNERS],
      values: {
        g: [{ s1: ' Ana ', s2: '60' }, { s1: ' ', s3: false }, { s1: 'Bia' }],
      },
      keyOf: fieldId,
    });

    expect(check).toEqual({
      ok: true,
      entries: [
        {
          label: 'Sócios',
          value:
            'Linha 1: Nome: Ana, Cota: 60, Assina: Não\nLinha 2: Nome: Bia, Assina: Não',
        },
      ],
      data: {
        g: [
          { s1: 'Ana', s2: 60, s3: false },
          { s1: 'Bia', s3: false },
        ],
      },
    });
  });

  it('nomeia a recusa pela posição da linha na tela', () => {
    const check = validateValues({
      fields: [PARTNERS],
      values: { g: [{}, { s2: 'muito' }] },
    });

    expect(check).toEqual({
      ok: false,
      missing: ['Sócios, linha 2: Nome'],
      invalid: ['Sócios, linha 2: Cota'],
    });
  });

  it('recusa o texto maior que a linha aceita, sem dado para a regra de exibição', () => {
    const longest = 'a'.repeat(MAX_ROW_TEXT);
    const field = PARTNERS;

    expect(readGroup({ field, value: [{ s1: longest }] }).state).toBe('filled');
    const reading = readGroup({ field, value: [{ s1: `${longest}a` }] });
    expect(reading.problems).toEqual([
      {
        row: 0,
        fieldId: 's1',
        kind: 'too-long',
        label: 'Sócios, linha 1: Nome',
      },
    ]);
    expect(reading.data).toBeUndefined();
    expect(
      validateValues({
        fields: [field],
        values: { g: [{ s1: `${longest}a` }] },
      }),
    ).toEqual({ ok: false, missing: [], invalid: ['Sócios, linha 1: Nome'] });
  });

  it('cobra a caixa obrigatória desmarcada na linha preenchida', () => {
    const fields = (PARTNERS.fields ?? []).map((sub) =>
      sub.type === 'checkbox' ? { ...sub, required: true } : sub,
    );
    const reading = readGroup({
      field: { ...PARTNERS, fields },
      value: [{ s1: 'Ana' }],
    });

    expect(reading.problems?.map((problem) => problem.label)).toEqual([
      'Sócios, linha 1: Assina',
    ]);
    expect(reading.data).toEqual([{ nome: 'Ana', assina: false }]);
  });

  it.each([
    ['texto', 'Ana'],
    ['lista de textos', ['Ana']],
    ['mais de 50 linhas', Array.from({ length: 51 }, () => ({ s1: 'Ana' }))],
  ])('recusa o grupo inteiro com %s', (_name, value) => {
    expect(
      validateValues({ fields: [PARTNERS], values: { g: value } }),
    ).toEqual({ ok: false, missing: [], invalid: ['Sócios'] });
  });

  it('cobra o grupo obrigatório só com linhas em branco', () => {
    expect(
      validateValues({ fields: [PARTNERS], values: { g: [{ s1: '' }] } }),
    ).toEqual({ ok: false, missing: ['Sócios'], invalid: [] });
  });

  it('não tem o que preencher no grupo sem subcampos', () => {
    const field = { ...PARTNERS, fields: undefined };

    expect(readGroup({ field, value: [{ s1: 'Ana' }] }).state).toBe('empty');
  });
});
