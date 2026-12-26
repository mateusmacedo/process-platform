import type { StepField } from '@/shared/process/fields';

import type { BlockKind } from '../model/blocks';
import { previewFields } from './preview-fields';

function field(values: Partial<StepField> & Pick<StepField, 'id'>): StepField {
  return { label: values.id, type: 'text', required: false, ...values };
}

const quantities = field({
  id: 'Quantidades',
  type: 'list',
  itemType: 'number',
});

interface PreviewParams {
  readonly fields: readonly StepField[];
  readonly kind?: BlockKind;
}

function preview({ fields, kind = 'human-task' }: Readonly<PreviewParams>) {
  const { shown, omitted, calculated } = previewFields({ fields, kind });
  return { shown: shown.map((item) => item.label), omitted, calculated };
}

describe('previewFields', () => {
  it('mostra os campos completos, na ordem do bloco', () => {
    const result = preview({ fields: [field({ id: 'Total' }), quantities] });

    expect(result.shown).toEqual(['Total', 'Quantidades']);
    expect(result.omitted).toEqual([]);
  });

  it('apara o nome e as opções e tira a opção repetida ou em branco', () => {
    const origin = field({
      id: 'origin',
      label: '  Origem ',
      type: 'choice',
      options: [' Loja', '', 'Site ', 'Loja'],
    });

    const { shown } = previewFields({ fields: [origin], kind: 'human-task' });

    expect(shown[0]?.label).toBe('Origem');
    expect(shown[0]?.options).toEqual(['Loja', 'Site']);
  });

  it.each([
    {
      lacking: 'sem nome',
      incomplete: field({ id: 'blank', label: '  ' }),
      name: 'Campo 2',
    },
    {
      lacking: 'de lista de opções sem opção escrita',
      incomplete: field({
        id: 'Motivo',
        type: 'choice',
        options: ['', ' '],
      }),
      name: 'Motivo',
    },
    {
      lacking: 'de lista de valores sem o tipo dos itens',
      incomplete: field({ id: 'Datas', type: 'list' }),
      name: 'Datas',
    },
  ])(
    'deixa de fora o campo $lacking e diz o nome dele',
    ({ incomplete, name }) => {
      const result = preview({ fields: [field({ id: 'Total' }), incomplete] });

      expect(result.shown).toEqual(['Total']);
      expect(result.omitted).toEqual([name]);
    },
  );

  it('deixa de fora a lista de valores no "para cada"', () => {
    const result = preview({
      fields: [field({ id: 'Total' }), quantities],
      kind: 'for-each',
    });

    expect(result.shown).toEqual(['Total']);
    expect(result.omitted).toEqual(['Quantidades']);
  });

  it('cita os campos que começam com um valor calculado, entre os mostrados', () => {
    const result = preview({
      fields: [
        field({ id: 'Total', initial: 'etapas.pedido.valor' }),
        field({ id: 'Nota' }),
        field({
          id: 'Motivo',
          type: 'choice',
          initial: 'etapas.pedido.motivo',
        }),
      ],
    });

    expect(result.calculated).toEqual(['Total']);
  });

  it('trata todo resultado do script como obrigatório, menos a caixa de marcação', () => {
    const { shown } = previewFields({
      fields: [
        field({ id: 'total', type: 'number' }),
        field({ id: 'aprovado', type: 'checkbox', required: true }),
      ],
      kind: 'script-task',
    });

    expect(shown.map(({ required }) => required)).toEqual([true, false]);
  });

  it('não mostra nada quando o bloco não tem campos', () => {
    expect(preview({ fields: [] })).toEqual({
      shown: [],
      omitted: [],
      calculated: [],
    });
  });
});

describe('previewFields com grupo', () => {
  const group: StepField = {
    id: 'g',
    label: 'Sócios',
    type: 'group',
    required: false,
    fields: [
      { id: 's', label: 'Participação', type: 'number', required: false },
    ],
  };

  it('mostra o grupo com a chave sugerida de cada subcampo', () => {
    const { shown } = previewFields({ fields: [group], kind: 'human-task' });

    expect(shown[0].fields?.[0].key).toBe('participacao');
  });

  it('deixa o grupo de fora na etapa que se repete', () => {
    const { omitted } = previewFields({
      fields: [group],
      kind: 'human-task',
      repeated: true,
    });

    expect(omitted).toEqual(['Sócios']);
  });

  it('deixa o grupo de fora no "para cada"', () => {
    const { omitted } = previewFields({ fields: [group], kind: 'for-each' });

    expect(omitted).toEqual(['Sócios']);
  });
});
