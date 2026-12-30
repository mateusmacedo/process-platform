import { parseFields } from './field-parsing';

function groupWith(fields: unknown) {
  return { id: 'g', label: 'Sócios', type: 'group', required: true, fields };
}

describe('campos lidos de um grupo', () => {
  it('lê os subcampos, sem os ilegíveis, os de outro tipo e os repetidos', () => {
    const [group] =
      parseFields([
        {
          ...groupWith([
            { id: 's1', label: 'Nome', type: 'text', key: 'nome' },
            { id: 's1', label: 'Outro', type: 'text' },
            {
              id: 's2',
              label: 'Apelido',
              type: 'text',
              key: 'nome',
              initial: '"x"',
              visibleWhen: 'true',
            },
            { id: 's3', label: 'Itens', type: 'list', itemType: 'text' },
            groupWith([{ id: 'n', label: 'N', type: 'text' }]),
            { id: 's4', type: 'text' },
          ]),
          initial: '[]',
        },
      ]) ?? [];

    expect(group?.initial).toBeUndefined();
    expect(group?.fields).toEqual([
      { id: 's1', label: 'Nome', type: 'text', required: false, key: 'nome' },
      {
        id: 's2',
        label: 'Apelido',
        type: 'text',
        required: false,
        visibleWhen: 'true',
      },
      {
        id: 's3',
        label: 'Itens',
        type: 'list',
        required: false,
        itemType: 'text',
      },
    ]);
  });

  it.each([
    ['sem subcampos', undefined],
    ['com subcampos ilegíveis', [{ id: 's1' }]],
  ])('tira o grupo %s', (_name, fields) => {
    expect(parseFields([groupWith(fields)])).toBeUndefined();
  });
});
