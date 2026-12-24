import { createDeclarationCommands } from './declaration-commands';
import { createEditorDocument, type EditorDocument } from './editor-document';
import type { EventDefinitionType } from './model/declarations';
import { SAMPLE_DECLARATIONS } from './model/declarations-test-kit';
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

function commandsOn(initial: EditorDocument) {
  let document = initial;
  const changes: DocumentChange[] = [];
  const commands = createDeclarationCommands({
    changeDocument: (change) => {
      changes.push(change);
      document = change.update(document);
    },
    createId: () => 'e-novo',
    path: [],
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

describe('createDeclarationCommands: escalação e sinal', () => {
  it.each([
    ['escalation', 'escalations', { escalationCode: 'AT' }, 'escalationRef'],
    ['signal', 'signals', {}, 'signalRef'],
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
