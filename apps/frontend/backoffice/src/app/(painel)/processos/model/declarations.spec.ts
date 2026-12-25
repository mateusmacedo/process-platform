import {
  definitionsOf,
  EMPTY_DECLARATIONS,
  hasEventDefinitions,
  isEmptyDeclarations,
  propertiesOf,
  withProperties,
} from './declarations';
import { ORDER_ITEM, SAMPLE_DECLARATIONS } from './declarations-test-kit';

describe('isEmptyDeclarations', () => {
  it('é vazia sem item, erro nem definição', () => {
    expect(isEmptyDeclarations(EMPTY_DECLARATIONS)).toBe(true);
    expect(isEmptyDeclarations(SAMPLE_DECLARATIONS)).toBe(false);
    expect(
      isEmptyDeclarations({
        ...EMPTY_DECLARATIONS,
        eventDefinitions: SAMPLE_DECLARATIONS.eventDefinitions,
      }),
    ).toBe(false);
  });

  it('conta a colaboração com participantes, e a que só tem o id vale como nenhuma', () => {
    const collaboration = { id: 'c', participants: [], messageFlows: [] };

    expect(isEmptyDeclarations({ ...EMPTY_DECLARATIONS, collaboration })).toBe(
      true,
    );
    expect(
      isEmptyDeclarations({
        ...EMPTY_DECLARATIONS,
        collaboration: { ...collaboration, participants: [{ id: 'p' }] },
      }),
    ).toBe(false);
  });
});

describe('propertiesOf e withProperties', () => {
  it('lê cada campo com o tipo que a tela mostra', () => {
    const properties = propertiesOf(ORDER_ITEM);

    expect(properties.map((property) => property.type)).toEqual([
      'text',
      'number',
      'boolean',
      'date',
      'choice',
    ]);
    expect(properties[0]).toMatchObject({
      name: 'motivo',
      title: 'Motivo',
      required: true,
    });
    expect(properties[4].options).toEqual(['site', 'loja']);
    expect(propertiesOf({ id: 'vazio' })).toEqual([]);
  });

  it('grava os mesmos campos no formato do documento', () => {
    const item = withProperties(ORDER_ITEM, propertiesOf(ORDER_ITEM));

    expect(item).toEqual(ORDER_ITEM);
  });

  it('cria a estrutura do item sem ela, com o valor inicial e sem obrigatórios', () => {
    const item = withProperties({ id: 'novo' }, [
      {
        name: 'total',
        title: '',
        type: 'number',
        options: [],
        required: false,
        defaultValue: 3,
      },
    ]);

    expect(item.structure).toEqual({
      type: 'object',
      properties: { total: { type: 'number', default: 3 } },
    });
  });
});

describe('definições do evento', () => {
  const carrier = {
    eventDefinitions: [{ id: 'd-1', type: 'error' as const }],
    eventDefinitionRefs: ['r-1', 'r-falta'],
  };

  it('dá as contidas e depois as referidas que existem', () => {
    const definitions = definitionsOf(carrier, SAMPLE_DECLARATIONS);

    expect(definitions.map((definition) => definition.id)).toEqual([
      'd-1',
      'r-1',
    ]);
    expect(definitionsOf({}, SAMPLE_DECLARATIONS)).toEqual([]);
  });

  it('diz quando o bloco tem definição', () => {
    expect(hasEventDefinitions({})).toBe(false);
    expect(hasEventDefinitions({ eventDefinitionRefs: ['r-1'] })).toBe(true);
    expect(hasEventDefinitions(carrier)).toBe(true);
  });
});
