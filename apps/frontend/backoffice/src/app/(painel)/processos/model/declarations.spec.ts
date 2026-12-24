import {
  definitionErrorName,
  definitionsOf,
  EMPTY_DECLARATIONS,
  errorNames,
  errorOf,
  hasEventDefinitions,
  isEmptyDeclarations,
  propertiesOf,
  reusableDefinitionLabel,
  structureOf,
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
    expect(errorNames(carrier, SAMPLE_DECLARATIONS)).toBe(
      'qualquer erro, Pedido inválido',
    );
  });

  it('diz quando o bloco tem definição', () => {
    expect(hasEventDefinitions({})).toBe(false);
    expect(hasEventDefinitions({ eventDefinitionRefs: ['r-1'] })).toBe(true);
    expect(hasEventDefinitions(carrier)).toBe(true);
  });

  it('acha o erro e a estrutura da definição', () => {
    const [shared] = SAMPLE_DECLARATIONS.eventDefinitions;

    expect(errorOf(shared, SAMPLE_DECLARATIONS)?.id).toBe('e-pedido');
    expect(structureOf(shared, SAMPLE_DECLARATIONS)).toBe(ORDER_ITEM);
    expect(
      structureOf({ id: 'd', type: 'error' }, SAMPLE_DECLARATIONS),
    ).toBeUndefined();
  });

  it('nomeia o erro que falta e o sem nome', () => {
    const declarations = {
      ...SAMPLE_DECLARATIONS,
      errors: [{ id: 'e-vazio', name: '  ' }],
    };

    expect(
      definitionErrorName(
        { id: 'd', type: 'error', errorRef: 'e-vazio' },
        declarations,
      ),
    ).toBe('erro sem nome');
    expect(
      definitionErrorName(
        { id: 'd', type: 'error', errorRef: 'sumiu' },
        declarations,
      ),
    ).toBe('erro que não existe');
  });

  it('rotula a definição reutilizável pela posição e pelo erro', () => {
    expect(
      reusableDefinitionLabel({
        declarations: SAMPLE_DECLARATIONS,
        definitionId: 'r-1',
      }),
    ).toBe('Definição reutilizável 1: Pedido inválido');
    expect(
      reusableDefinitionLabel({
        declarations: SAMPLE_DECLARATIONS,
        definitionId: 'r-9',
      }),
    ).toBe('Definição que não existe');
  });
});
