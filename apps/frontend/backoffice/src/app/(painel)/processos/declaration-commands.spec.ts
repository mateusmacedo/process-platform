import { createDeclarationCommands } from './declaration-commands';
import { createEditorDocument, type EditorDocument } from './editor-document';
import type { EventDefinitionType } from './model/declarations';
import { SAMPLE_DECLARATIONS } from './model/declarations-test-kit';
import type { ProcessPath } from './model/subprocess';
import type { DocumentChange } from './use-document-history';

const position = { x: 0, y: 0 };

function documentWith(
  declarations?: typeof SAMPLE_DECLARATIONS,
  type: EventDefinitionType = 'error',
) {
  return createEditorDocument({
    declarations,
    graph: {
      nodes: [
        {
          id: 'fim',
          type: 'end',
          position,
          data: {
            label: 'Falhou',
            eventDefinitions: [{ id: 'd-1', type }],
          },
        },
      ],
      edges: [],
    },
  });
}

function commandsOn(initial: EditorDocument, path: ProcessPath = []) {
  let document = initial;
  const changes: DocumentChange[] = [];
  const commands = createDeclarationCommands({
    changeDocument: (change) => {
      changes.push(change);
      document = change.update(document);
    },
    createId: () => 'e-novo',
    path,
  });
  return { commands, changes, current: () => document };
}

describe('createDeclarationCommands', () => {
  it('muda as definições do documento, com a chave do desfazer', () => {
    const { commands, changes, current } = commandsOn(documentWith());

    commands.changeDeclarations({
      key: 'nome',
      update: () => SAMPLE_DECLARATIONS,
    });

    expect(changes[0].key).toBe('nome');
    expect(current().declarations).toBe(SAMPLE_DECLARATIONS);
  });

  it('renomeia o item nas definições e nos objetos de dados no mesmo passo', () => {
    const { commands, changes, current } = commandsOn(
      createEditorDocument({
        declarations: SAMPLE_DECLARATIONS,
        graph: {
          nodes: [
            {
              id: 'pedido',
              type: 'data-object',
              position,
              data: { label: 'Pedido', itemRef: 'pedido_invalido' },
            },
          ],
          edges: [],
        },
      }),
    );

    commands.changeDeclarations({
      update: () => SAMPLE_DECLARATIONS,
      renamedItem: { from: 'pedido_invalido', to: 'pedido' },
    });

    expect(changes).toHaveLength(1);
    expect(current().graph.nodes[0].data.itemRef).toBe('pedido');
  });

  it('não troca o documento quando nada muda', () => {
    const initial = documentWith(SAMPLE_DECLARATIONS);
    const { commands, current } = commandsOn(initial);

    commands.changeDeclarations({ update: (declarations) => declarations });

    expect(current()).toBe(initial);
  });

  it('cria o erro e o escolhe na definição do bloco num passo só', () => {
    const { commands, changes, current } = commandsOn(documentWith());

    commands.createDeclarationFor({
      nodeId: 'fim',
      definitionId: 'd-1',
      type: 'error',
      name: ' Recusado ',
      code: ' REC ',
    });

    expect(changes).toHaveLength(1);
    expect(current().declarations?.errors).toEqual([
      { id: 'e-novo', name: 'Recusado', errorCode: 'REC' },
    ]);
    expect(current().graph.nodes[0].data.eventDefinitions).toEqual([
      { id: 'd-1', type: 'error', errorRef: 'e-novo' },
    ]);
  });

  it('põe a definição no bloco e escolhe nela a mensagem criada, num passo só', () => {
    const { commands, changes, current } = commandsOn(documentWith());

    commands.createDeclarationFor({
      nodeId: 'fim',
      definitionId: 'd-novo',
      type: 'message',
      name: 'Pedido',
      code: '',
      patch: {
        trigger: undefined,
        eventDefinitions: [{ id: 'd-novo', type: 'message' }],
      },
    });

    expect(changes).toHaveLength(1);
    expect(current().declarations?.messages).toEqual([
      { id: 'e-novo', name: 'Pedido' },
    ]);
    expect(current().graph.nodes[0].data.eventDefinitions).toEqual([
      { id: 'd-novo', type: 'message', messageRef: 'e-novo' },
    ]);
  });

  it('cria o erro sem código e ignora o bloco que não existe', () => {
    const { commands, current } = commandsOn(documentWith());

    commands.createDeclarationFor({
      nodeId: 'sumiu',
      definitionId: 'd-1',
      type: 'error',
      name: 'Outro',
      code: ' ',
    });

    expect(current().declarations?.errors).toEqual([
      { id: 'e-novo', name: 'Outro' },
    ]);
    expect(current().graph.nodes[0].data.eventDefinitions).toEqual([
      { id: 'd-1', type: 'error' },
    ]);
  });
});

describe('createDeclarationCommands: documento sem definições', () => {
  it('muda a partir de definições vazias', () => {
    const { commands, current } = commandsOn(documentWith());

    commands.changeDeclarations({
      update: (declared) => ({
        ...declared,
        errors: SAMPLE_DECLARATIONS.errors,
      }),
    });

    expect(current().declarations?.errors).toEqual(SAMPLE_DECLARATIONS.errors);
    expect(current().declarations?.itemDefinitions).toEqual([]);
  });
});

describe('createDeclarationCommands: dado do processo numa definição', () => {
  const task = {
    id: 'pedir',
    type: 'human-task',
    position,
    data: { label: 'Pedido' },
  };
  const pick = { nodeId: 'pedir', stepKey: 'pedido', dataKey: 'valor' };

  it('grava no processo principal a chave do bloco citado, com um subprocesso aberto', () => {
    const { commands, changes, current } = commandsOn(
      createEditorDocument({ graph: { nodes: [task], edges: [] } }),
      ['sub'],
    );

    commands.pinDataKeys(pick);

    expect(changes).toHaveLength(1);
    expect(current().graph.nodes[0].data.key).toBe('pedido');
  });

  it('não troca o documento quando a chave já está gravada', () => {
    const data = { ...task.data, key: 'pedido' };
    const initial = createEditorDocument({
      graph: { nodes: [{ ...task, data }], edges: [] },
    });
    const { commands, current } = commandsOn(initial);

    commands.pinDataKeys(pick);

    expect(current()).toBe(initial);
  });
});

describe('createDeclarationCommands: mensagem de uma tarefa', () => {
  it('cria a mensagem e a escolhe na tarefa num passo só, no lugar da atividade', () => {
    const { commands, changes, current } = commandsOn(
      createEditorDocument({
        graph: {
          nodes: [
            {
              id: 'enviar',
              type: 'send-message',
              position,
              data: { label: 'Enviar', activityType: 'email.send.v1' },
            },
          ],
          edges: [],
        },
      }),
    );

    commands.createDeclarationFor({
      nodeId: 'enviar',
      type: 'message',
      name: ' pedido.criado ',
      code: '',
    });

    expect(changes).toHaveLength(1);
    expect(current().declarations?.messages).toEqual([
      { id: 'e-novo', name: 'pedido.criado' },
    ]);
    expect(current().graph.nodes[0].data).toEqual({
      label: 'Enviar',
      messageRef: 'e-novo',
    });
  });
});

describe('createDeclarationCommands: escalação, sinal e mensagem', () => {
  it.each([
    ['escalation', 'escalations', { escalationCode: 'AT' }, 'escalationRef'],
    ['signal', 'signals', {}, 'signalRef'],
    ['message', 'messages', {}, 'messageRef'],
  ] as const)(
    'cria a declaração e a escolhe no evento (%s)',
    (type, listKey, code, ref) => {
      const { commands, current } = commandsOn(documentWith(undefined, type));

      commands.createDeclarationFor({
        nodeId: 'fim',
        definitionId: 'd-1',
        type,
        name: ' Atraso ',
        code: type === 'escalation' ? 'AT' : '',
      });

      expect(current().declarations?.[listKey]).toEqual([
        { id: 'e-novo', name: 'Atraso', ...code },
      ]);
      expect(current().graph.nodes[0].data.eventDefinitions).toEqual([
        { id: 'd-1', type, [ref]: 'e-novo' },
      ]);
    },
  );
});
