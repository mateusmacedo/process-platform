/** Aplicar a proposta dá ids do processo e nomes livres; trocar a conexão e remover levam o que depende. */
import {
  connectContract,
  contractConnection,
  contractUsage,
  importContract,
  reconnectBlocks,
  removeContract,
} from './contract-edits';
import { EMPTY_DECLARATIONS } from './declarations';
import { proposalIds } from './proposal-ids';
import {
  LIST_OPERATION,
  proposalOf,
  RESERVE_OPERATION,
  sequence,
} from './proposal-test-kit';
import { block } from './test-graph';

const proposal = proposalOf(RESERVE_OPERATION);

function imported() {
  return importContract({
    declarations: EMPTY_DECLARATIONS,
    proposal,
    createId: sequence('a'),
    connectionId: 'con-1',
  });
}

describe('importContract', () => {
  it('troca todos os ids e nenhuma referência aponta para os da proposta', () => {
    const declarations = imported();
    const text = JSON.stringify(declarations);

    for (const id of proposalIds(proposal)) {
      expect(text).not.toContain(`"${id}"`);
    }
    const [operation] = declarations.interfaces[0].operations;
    const [contract] = declarations.serviceContracts;
    expect(operation.implementationRef).toBe(contract.bindings[0].id);
    expect(declarations.interfaces[0].implementationRef).toBe(contract.id);
    expect(declarations.messages[0].id).toBe(operation.inMessageRef);
    expect(declarations.errors[0].id).toBe(operation.errorRefs[0]);
    expect(contractConnection({ declarations, contractId: contract.id })).toBe(
      'con-1',
    );
  });

  it('põe um número no fim do nome que já existe', () => {
    const again = importContract({
      declarations: imported(),
      proposal,
      createId: sequence('b'),
    });

    expect(again.serviceContracts.map(({ name }) => name)).toEqual([
      'Estoque',
      'Estoque 2',
    ]);
    expect(again.interfaces.map(({ name }) => name)).toEqual([
      'Estoque',
      'Estoque 2',
    ]);
    expect(again.messages.map(({ name }) => name)).toEqual([
      'Reservar: pedido',
      'Reservar: pedido 2',
    ]);
    expect(again.endPoints[1].connectionId).toBeUndefined();
  });

  it('usa o nome escrito para a mensagem do exemplo', () => {
    const declarations = importContract({
      declarations: EMPTY_DECLARATIONS,
      proposal,
      createId: sequence('c'),
      messageName: ' Pedido pago ',
    });

    expect(declarations.messages[0].name).toBe('Pedido pago');
  });
});

describe('conexão do serviço', () => {
  const declarations = imported();
  const [contract] = declarations.serviceContracts;
  const operationRef = declarations.interfaces[0].operations[0].id;
  const on = { declarations, contractId: contract.id };

  it('troca e tira a conexão do ponto de acesso', () => {
    const changed = connectContract({ ...on, connectionId: 'con-2' });
    const cleared = connectContract({ ...on, connectionId: undefined });

    expect(changed.endPoints[0].connectionId).toBe('con-2');
    expect(cleared.endPoints[0]).not.toHaveProperty('connectionId');
  });

  it('muda só os blocos que ainda usavam a antiga, inclusive dentro de subprocesso', () => {
    const call = (id: string, connectionId: string) =>
      block({
        id,
        type: 'automated-task',
        data: { label: id, operationRef, connectionId },
      });
    const inner = { nodes: [call('dentro', 'con-1')], edges: [] };
    const graph = {
      nodes: [
        call('antiga', 'con-1'),
        call('outra', 'con-9'),
        block({
          id: 'sub',
          type: 'subprocess',
          data: { label: 'Sub', process: inner },
        }),
      ],
      edges: [],
    };

    const { nodes } = reconnectBlocks({
      ...on,
      graph,
      from: 'con-1',
      to: 'con-2',
    });

    expect(nodes[0].data.connectionId).toBe('con-2');
    expect(nodes[1].data.connectionId).toBe('con-9');
    expect(nodes[2].data.process?.nodes[0]?.data.connectionId).toBe('con-2');
  });

  it('diz onde o contrato é usado', () => {
    const graph = {
      nodes: [
        block({
          id: 'n',
          type: 'automated-task',
          data: { label: 'Reservar item', operationRef },
        }),
      ],
      edges: [],
    };

    expect(contractUsage({ ...on, graph })).toEqual(['bloco "Reservar item"']);
  });
});

describe('removeContract', () => {
  const graph = { nodes: [], edges: [] };

  it('tira o contrato, as interfaces e o que só elas usavam', () => {
    const declarations = importContract({
      declarations: EMPTY_DECLARATIONS,
      proposal: proposalOf(RESERVE_OPERATION, LIST_OPERATION),
      createId: sequence('d'),
    });

    const removed = removeContract({
      graph,
      declarations,
      contractId: declarations.serviceContracts[0].id,
    });

    expect(removed).toEqual(EMPTY_DECLARATIONS);
  });

  it('deixa a mensagem que um bloco ainda usa, com o item dela', () => {
    const declarations = imported();
    const [message] = declarations.messages;
    const used = {
      nodes: [
        block({
          id: 'm',
          type: 'send-message',
          data: { label: 'Envio', messageRef: message.id },
        }),
      ],
      edges: [],
    };

    const removed = removeContract({
      graph: used,
      declarations,
      contractId: declarations.serviceContracts[0].id,
    });

    expect(removed.messages).toEqual([message]);
    expect(removed.itemDefinitions).toHaveLength(1);
    expect(removed.errors).toEqual([]);
    expect(removed.serviceContracts).toEqual([]);
  });
});
