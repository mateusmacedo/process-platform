import { declarationIds, declarationUsage } from './declaration-edits';
import { EMPTY_DECLARATIONS } from './declarations';
import { SERVICE_DECLARATIONS } from './declarations-test-kit';
import {
  addInterface,
  addOperation,
  changeInterface,
  changeOperation,
  removeInterface,
  removeOperation,
  withOfferedInterface,
  withOperationError,
} from './interface-edits';
import { operationUsage } from './interface-usage';

const EMPTY_GRAPH = { nodes: [], edges: [] };

const operationsOf = (declarations: typeof SERVICE_DECLARATIONS, index = 0) =>
  declarations.interfaces[index]?.operations;

describe('interfaces', () => {
  it('cria com um nome livre e sem operações, e muda só a escolhida', () => {
    const one = addInterface({ declarations: EMPTY_DECLARATIONS, id: 'i-1' });
    const two = addInterface({ declarations: one, id: 'i-2' });
    const changed = changeInterface({
      declarations: two,
      id: 'i-2',
      change: (declared) => ({ ...declared, name: 'Estoque' }),
    });

    expect(changed.interfaces).toEqual([
      { id: 'i-1', name: 'servico_1', operations: [] },
      { id: 'i-2', name: 'Estoque', operations: [] },
    ]);
    expect(two.interfaces[1]?.name).toBe('servico_2');
  });

  it('oferece uma vez só, no fim, e deixa de oferecer', () => {
    const declarations = withOfferedInterface({
      declarations: {
        ...SERVICE_DECLARATIONS,
        supportedInterfaceRefs: ['i-cobranca', 'i-estoque', 'i-cobranca'],
      },
      id: 'i-cobranca',
      offered: true,
    });

    expect(declarations.supportedInterfaceRefs).toEqual([
      'i-estoque',
      'i-cobranca',
    ]);
    expect(
      withOfferedInterface({ declarations, id: 'i-estoque', offered: false })
        .supportedInterfaceRefs,
    ).toEqual(['i-cobranca']);
  });

  it('ao sair, leva as operações, e o processo deixa de oferecê-la', () => {
    const removed = removeInterface({
      declarations: SERVICE_DECLARATIONS,
      id: 'i-estoque',
    });

    expect(removed.interfaces.map(({ id }) => id)).toEqual(['i-cobranca']);
    expect(removed.supportedInterfaceRefs).toEqual([]);
  });
});

describe('operações', () => {
  const target = {
    declarations: SERVICE_DECLARATIONS,
    interfaceId: 'i-estoque',
  };

  it('cria no fim da interface, com a mensagem de entrada por escolher', () => {
    const added = addOperation({ ...target, id: 'o-nova' });

    expect(operationsOf(added)?.at(-1)).toEqual({
      id: 'o-nova',
      name: 'operacao_1',
      inMessageRef: '',
      errorRefs: [],
    });
    expect(operationsOf(added, 1)).toEqual(
      operationsOf(SERVICE_DECLARATIONS, 1),
    );
  });

  it('muda e tira só a operação escolhida', () => {
    const changed = changeOperation({
      ...target,
      id: 'o-avisar',
      change: (operation) => ({ ...operation, name: 'Avisar' }),
    });
    const removed = removeOperation({ ...target, id: 'o-reservar' });

    expect(operationsOf(changed)?.map(({ name }) => name)).toEqual([
      'Reservar itens',
      'Avisar',
    ]);
    expect(operationsOf(removed)?.map(({ id }) => id)).toEqual(['o-avisar']);
  });

  it('marca o erro uma vez só e o desmarca', () => {
    const operation = {
      id: 'o-1',
      name: 'Reservar',
      inMessageRef: 'm-pedido',
      errorRefs: ['e-1', 'e-2', 'e-1'],
    };

    expect(
      withOperationError({ operation, errorId: 'e-1', included: true })
        .errorRefs,
    ).toEqual(['e-2', 'e-1']);
    expect(
      withOperationError({ operation, errorId: 'e-1', included: false })
        .errorRefs,
    ).toEqual(['e-2']);
  });
});

describe('uso', () => {
  it('conta os ids das interfaces e das operações entre os do documento', () => {
    const ids = declarationIds({
      graph: EMPTY_GRAPH,
      declarations: SERVICE_DECLARATIONS,
    });

    expect(ids).toContain('i-estoque');
    expect(ids).toContain('o-reservar');
  });

  it('diz quais operações usam a mensagem e o erro', () => {
    const usage = { graph: EMPTY_GRAPH, declarations: SERVICE_DECLARATIONS };

    expect(
      declarationUsage({ ...usage, type: 'message', id: 'm-reserva' }),
    ).toEqual(['operação "Reservar itens" da interface "Estoque"']);
    expect(
      declarationUsage({ ...usage, type: 'message', id: 'm-pedido' }),
    ).toEqual([
      'operação "Reservar itens" da interface "Estoque"',
      'operação "Cobrar o pedido" da interface "Cobrança"',
    ]);
    expect(
      declarationUsage({ ...usage, type: 'error', id: 'e-estoque' }),
    ).toContain('operação "Reservar itens" da interface "Estoque"');
    expect(
      declarationUsage({ ...usage, type: 'signal', id: 'm-reserva' }),
    ).toEqual([]);
  });

  it('acha a operação escolhida no bloco, na definição contida e na reutilizável', () => {
    const position = { x: 0, y: 0 };
    const chosen = { id: 'd-1', type: 'message', operationRef: 'o-avisar' };
    const graph = {
      nodes: [
        {
          id: 'a',
          type: 'automated-task',
          position,
          data: { label: 'Reservar', operationRef: 'o-reservar' },
        },
        {
          id: 's',
          type: 'subprocess',
          position,
          data: {
            label: 'Entrega',
            process: {
              nodes: [
                {
                  id: 'e',
                  type: 'intermediate-event',
                  position,
                  data: { label: 'Avisado', eventDefinitions: [chosen] },
                },
              ],
              edges: [],
            },
          },
        },
      ],
      edges: [],
    } as Parameters<typeof operationUsage>[0]['graph'];
    const declarations = {
      ...SERVICE_DECLARATIONS,
      eventDefinitions: [
        { id: 'd-2', type: 'message', operationRef: 'o-avisar' } as const,
      ],
    };

    expect(
      operationUsage({
        graph,
        declarations,
        operationIds: ['o-reservar', 'o-avisar'],
      }),
    ).toEqual([
      'uma definição reutilizável',
      'bloco "Reservar"',
      'bloco "Entrega › Avisado"',
    ]);
    expect(
      operationUsage({ graph, declarations, operationIds: ['o-cobrar'] }),
    ).toEqual([]);
  });
});
