/** O rascunho grava e lê as interfaces, as que o processo oferece e a operação que cada bloco e cada mensagem escolhe. */
import type { GraphNode } from './blocks';
import { type Declarations, EMPTY_DECLARATIONS } from './declarations';
import { SERVICE_DECLARATIONS } from './declarations-test-kit';
import { DOCUMENT_VERSION } from './document';
import { parseDocument, serializeDocument } from './draft';
import { block } from './test-graph';

interface SavedParams {
  readonly nodes?: readonly GraphNode[];
  readonly declarations: Declarations;
}

function savedText({ nodes = [], declarations }: SavedParams): string {
  return serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: { nodes, edges: [] },
    declarations,
  });
}

const call = block({
  id: 'reservar',
  type: 'automated-task',
  data: {
    label: 'Reservar',
    operationRef: 'o-reservar',
    activityType: 'http.request.v1',
  },
});

const send = block({
  id: 'enviar',
  type: 'send-message',
  data: {
    label: 'Enviar',
    messageRef: 'm-pedido',
    operationRef: 'platform.message.m-pedido.v1',
  },
});

const receive = block({
  id: 'receber',
  type: 'receive-task',
  data: {
    label: 'Receber',
    messageRef: 'm-reserva',
    operationRef: 'o-reservar',
  },
});

const wait = block({
  id: 'esperar',
  type: 'wait-event',
  data: {
    label: 'Esperar',
    eventDefinitions: [
      {
        id: 'd-1',
        type: 'message',
        messageRef: 'm-reserva',
        operationRef: 'o-reservar',
      },
    ],
  },
});

const inner = block({
  id: 'por-dentro',
  type: 'subprocess',
  data: { label: 'Por dentro', process: { nodes: [call, wait], edges: [] } },
});

describe('rascunho com interfaces de serviço', () => {
  it('grava e lê as interfaces e a operação de cada bloco e de cada definição, também dentro do subprocesso', () => {
    const nodes = [call, send, receive, wait, inner];
    const declarations: Declarations = {
      ...SERVICE_DECLARATIONS,
      eventDefinitions: [
        {
          id: 'r-reserva',
          type: 'message',
          messageRef: 'm-reserva',
          operationRef: 'o-reservar',
        },
      ],
    };

    const parsed = parseDocument(savedText({ nodes, declarations }));

    expect(parsed?.adjusted).toBe(0);
    expect(parsed?.document.declarations).toEqual(declarations);
    expect(parsed?.document.graph.nodes.map((node) => node.data)).toEqual(
      nodes.map((node) => node.data),
    );
  });

  it('grava de novo o mesmo texto que leu', () => {
    const text = savedText({ declarations: SERVICE_DECLARATIONS });
    const declarations = parseDocument(text)?.document.declarations;

    expect(declarations).toBeDefined();
    expect(savedText({ declarations: declarations as Declarations })).toBe(
      text,
    );
  });

  it('grava a operação sem resposta sem o membro dela, e nenhum membro nulo', () => {
    const saved = JSON.parse(
      savedText({ declarations: SERVICE_DECLARATIONS }),
    ).declarations;

    expect(saved.interfaces[0].operations[1]).toEqual({
      id: 'o-avisar',
      name: 'Avisar o depósito',
      inMessageRef: 'm-aviso',
      errorRefs: [],
    });
    expect(JSON.stringify(saved)).not.toContain('null');
  });

  it('não perde as definições do processo que só declara interfaces ou só diz oferecer uma', () => {
    const { interfaces, supportedInterfaceRefs } = SERVICE_DECLARATIONS;
    const alone: Declarations[] = [
      { ...EMPTY_DECLARATIONS, interfaces },
      { ...EMPTY_DECLARATIONS, supportedInterfaceRefs },
    ];

    for (const declarations of alone) {
      const parsed = parseDocument(savedText({ declarations }));

      expect(parsed?.document.declarations).toEqual(declarations);
    }
  });

  it('não grava os membros quando nada foi declarado neles', () => {
    const text = savedText({
      declarations: {
        ...SERVICE_DECLARATIONS,
        interfaces: [],
        supportedInterfaceRefs: [],
      },
    });

    expect(text).not.toContain('nterface');
  });
});
