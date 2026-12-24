import { SAMPLE_DECLARATIONS } from './declarations-test-kit';
import {
  addDefinition,
  addReference,
  chooseDeclaration,
  moveDefinition,
  needsDataEntry,
  removeDefinition,
  removeMapping,
  requiredEntries,
  setOutputKey,
  setPayload,
} from './event-data';

const declarations = SAMPLE_DECLARATIONS;
const ORDER = { id: 'd-1', type: 'error' as const, errorRef: 'e-pedido' };
const STOCK = { id: 'd-2', type: 'error' as const, errorRef: 'e-estoque' };
const both = { eventDefinitions: [ORDER, STOCK] };

describe('definições do bloco', () => {
  it('acrescenta a definição contida e a referência, sem campos vazios', () => {
    expect(
      addDefinition({ data: {}, declarations, definition: ORDER }),
    ).toEqual({
      eventDefinitions: [ORDER],
      eventDefinitionRefs: undefined,
      eventInputs: undefined,
      eventOutputs: undefined,
    });
    expect(
      addReference({ data: {}, declarations, definitionId: 'r-1' })
        .eventDefinitionRefs,
    ).toEqual(['r-1']);
  });

  it('remove a definição com a carga e a captura dela', () => {
    const data = {
      ...both,
      eventOutputs: [{ definitionId: 'd-1', key: 'pedido' }],
    };

    const patch = removeDefinition({
      data,
      declarations,
      definitionId: 'd-1',
    });

    expect(patch.eventDefinitions).toEqual([STOCK]);
    expect(patch.eventOutputs).toBeUndefined();
  });

  it('muda a ordem da definição e da captura junto', () => {
    const data = {
      ...both,
      eventOutputs: [
        { definitionId: 'd-1', key: 'um' },
        { definitionId: 'd-2', key: 'dois' },
      ],
    };

    const patch = moveDefinition({
      data,
      declarations,
      definitionId: 'd-2',
      offset: -1,
    });

    expect(patch.eventDefinitions).toEqual([STOCK, ORDER]);
    expect(patch.eventOutputs?.map((output) => output.key)).toEqual([
      'dois',
      'um',
    ]);
  });

  it('não move além das pontas', () => {
    const patch = moveDefinition({
      data: both,
      declarations,
      definitionId: 'd-1',
      offset: -1,
    });

    expect(patch.eventDefinitions).toEqual([ORDER, STOCK]);
  });

  it('escolhe o erro ou deixa qualquer erro', () => {
    const data = { eventDefinitions: [ORDER, STOCK] };

    const chosen = chooseDeclaration({
      data,
      declarations,
      definitionId: 'd-2',
      ref: 'e-pedido',
    });
    const any = chooseDeclaration({
      data,
      declarations,
      definitionId: 'd-1',
      ref: undefined,
    });

    expect(chosen.eventDefinitions?.[1]).toMatchObject({
      errorRef: 'e-pedido',
    });
    expect(any.eventDefinitions?.[0]).toEqual({ id: 'd-1', type: 'error' });
  });
});

describe('carga e captura', () => {
  const createId = () => 'm-novo';

  it('grava, altera e apaga a expressão de um campo', () => {
    const data = { eventDefinitions: [ORDER] };
    const params = {
      data,
      declarations,
      definitionId: 'd-1',
      property: 'motivo',
      createId,
    };

    const added = setPayload({ ...params, expression: 'a' });
    const changed = setPayload({
      ...params,
      data: { ...data, eventInputs: added.eventInputs },
      expression: 'b',
    });
    const cleared = setPayload({
      ...params,
      data: { ...data, eventInputs: changed.eventInputs },
      expression: '',
    });

    expect(added.eventInputs).toEqual([
      {
        definitionId: 'd-1',
        mappings: [{ id: 'm-novo', key: 'motivo', expression: 'a' }],
      },
    ]);
    expect(changed.eventInputs?.[0].mappings[0].expression).toBe('b');
    expect(cleared.eventInputs).toBeUndefined();
  });

  it('mantém a entrada vazia quando há mais de uma definição', () => {
    const patch = setPayload({
      data: both,
      declarations,
      definitionId: 'd-1',
      property: 'motivo',
      expression: '',
      createId,
    });

    expect(patch.eventInputs).toEqual([{ definitionId: 'd-1', mappings: [] }]);
  });

  it('tira uma expressão pelo id', () => {
    const data = {
      eventDefinitions: [ORDER],
      eventInputs: [
        {
          definitionId: 'd-1',
          mappings: [{ id: 'm-1', key: 'antigo', expression: 'x' }],
        },
        { definitionId: 'outra', mappings: [] },
      ],
    };

    const patch = removeMapping({
      data,
      declarations,
      definitionId: 'd-1',
      mappingId: 'm-1',
    });

    expect(patch.eventInputs).toEqual([{ definitionId: 'd-1', mappings: [] }]);
  });

  it('grava a chave da captura e tira quando fica vazia', () => {
    const data = {
      eventDefinitions: [ORDER],
      eventOutputs: [{ definitionId: 'd-1', key: 'um' }],
    };
    const params = { data, declarations, definitionId: 'd-1' };

    expect(setOutputKey({ ...params, key: 'dois' }).eventOutputs).toEqual([
      { definitionId: 'd-1', key: 'dois' },
    ]);
    expect(setOutputKey({ ...params, key: '' }).eventOutputs).toBeUndefined();
  });

  it('diz quais definições precisam de entrada', () => {
    const lone = { eventDefinitions: [STOCK] };

    expect(
      needsDataEntry({ data: lone, definition: STOCK, declarations }),
    ).toBe(false);
    expect(
      needsDataEntry({ data: both, definition: STOCK, declarations }),
    ).toBe(true);
    expect(
      needsDataEntry({ data: both, definition: ORDER, declarations }),
    ).toBe(true);
  });
});

describe('requiredEntries', () => {
  const takenKeys = new Set(['sem_estoque']);

  it('não pede nada sem estrutura nem com um só lançamento', () => {
    expect(
      requiredEntries({
        data: { eventDefinitions: [STOCK] },
        declarations,
        role: 'catch',
        takenKeys,
      }),
    ).toEqual({});
    expect(
      requiredEntries({
        data: { eventDefinitions: [ORDER] },
        declarations,
        role: 'throw',
        takenKeys,
      }),
    ).toEqual({});
  });

  it('completa a carga vazia de cada definição lançada', () => {
    const patch = requiredEntries({
      data: both,
      declarations,
      role: 'throw',
      takenKeys,
    });

    expect(patch.eventInputs).toEqual([
      { definitionId: 'd-1', mappings: [] },
      { definitionId: 'd-2', mappings: [] },
    ]);
  });

  it('sugere chaves livres para as capturas que faltam', () => {
    const data = {
      ...both,
      eventOutputs: [{ definitionId: 'd-1', key: 'pedido' }],
    };

    const patch = requiredEntries({
      data,
      declarations,
      role: 'catch',
      takenKeys,
    });

    expect(patch.eventOutputs).toEqual([
      { definitionId: 'd-1', key: 'pedido' },
      { definitionId: 'd-2', key: 'sem_estoque_2' },
    ]);
  });

  it('usa "erro" para a captura de qualquer erro', () => {
    const patch = requiredEntries({
      data: { eventDefinitions: [ORDER, { id: 'd-3', type: 'error' }] },
      declarations,
      role: 'catch',
      takenKeys,
    });

    expect(patch.eventOutputs?.map((output) => output.key)).toEqual([
      'pedido_invalido',
      'erro',
    ]);
  });
});
