import {
  fieldTypes,
  groupFits,
  listItemTypes,
  newField,
  retypedField,
  withInnerFields,
} from './structure-field-edits';
import type { StructureField } from './structure-fields';

const FIELD = newField('campo');

const ADDRESS: StructureField = {
  type: 'group',
  name: 'endereco',
  title: 'Endereço',
  required: true,
  closed: true,
  fields: [FIELD],
};

const LINES: StructureField = {
  type: 'list',
  name: 'itens',
  title: '',
  required: false,
  item: { type: 'group', closed: true, fields: [FIELD] },
};

describe('tipos oferecidos', () => {
  it('oferece grupo e lista até o quarto nível e, no quinto, só a lista de valores', () => {
    expect(groupFits(4)).toBe(true);
    expect(groupFits(5)).toBe(false);
    expect(fieldTypes({ level: 4, current: 'text' })).toEqual([
      'text',
      'date',
      'choice',
      'number',
      'boolean',
      'group',
      'list',
    ]);
    expect(fieldTypes({ level: 5, current: 'text' })).not.toContain('group');
    expect(fieldTypes({ level: 5, current: 'text' })).toContain('list');
    expect(listItemTypes({ level: 5, current: 'text' })).not.toContain('group');
    expect(listItemTypes({ level: 1, current: 'text' })).not.toContain('list');
  });

  it('mantém na lista o grupo que o documento já tem fora do limite', () => {
    expect(fieldTypes({ level: 5, current: 'group' })).toContain('group');
    expect(listItemTypes({ level: 5, current: 'group' })).toContain('group');
  });
});

describe('retypedField', () => {
  it('mantém o nome, o título e a obrigação e tira o que era do tipo de antes', () => {
    expect(retypedField({ field: ADDRESS, type: 'text' })).toEqual({
      name: 'endereco',
      title: 'Endereço',
      required: true,
      type: 'text',
      options: [],
    });
  });

  it('dá uma opção ao campo de opções e nenhum campo ao grupo', () => {
    expect(retypedField({ field: FIELD, type: 'choice' })).toMatchObject({
      type: 'choice',
      options: ['Opção 1'],
    });
    expect(retypedField({ field: FIELD, type: 'group' })).toMatchObject({
      type: 'group',
      fields: [],
      closed: false,
    });
  });

  it('começa a lista com itens de texto', () => {
    expect(retypedField({ field: FIELD, type: 'list' })).toEqual({
      name: 'campo',
      title: '',
      required: false,
      type: 'list',
      item: { type: 'text', options: [] },
    });
  });
});

describe('withInnerFields', () => {
  it('troca os campos do grupo e os do grupo de cada item da lista', () => {
    const fields = [newField('rua'), newField('uf')];

    expect(withInnerFields({ field: ADDRESS, fields })).toEqual({
      ...ADDRESS,
      fields,
    });
    expect(withInnerFields({ field: LINES, fields })).toEqual({
      ...LINES,
      item: { type: 'group', closed: true, fields },
    });
  });

  it('deixa como está o campo que não guarda campos', () => {
    const list = retypedField({ field: FIELD, type: 'list' });

    expect(withInnerFields({ field: FIELD, fields: [FIELD] })).toBe(FIELD);
    expect(withInnerFields({ field: list, fields: [FIELD] })).toBe(list);
  });
});
