/** O que os eventos e as mensagens mudam no catálogo de dados, na cópia e na gravação do rascunho. */
import { copySelection, pasteClip } from './clipboard';
import { offeredSteps, takenDataKeys } from './data-catalog';
import {
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
} from './declarations-test-kit';
import { DOCUMENT_VERSION } from './document';
import { parseDocument, serializeDocument } from './draft';
import { block, sequentialIds } from './test-graph';

const boundary = block({
  id: 'b',
  type: 'exception',
  data: {
    label: 'Recusa',
    eventDefinitions: [
      { id: 'd-1', type: 'error', errorRef: 'e-pedido' },
      { id: 'd-2', type: 'error', errorRef: 'e-estoque' },
    ],
    eventDefinitionRefs: ['r-1'],
    eventOutputs: [
      { definitionId: 'd-1', key: 'recusa' },
      { definitionId: 'd-2', key: 'Ruim' },
      { definitionId: 'sumiu', key: 'outra' },
    ],
  },
});

const graph = { nodes: [boundary], edges: [] };

describe('captura no catálogo de dados', () => {
  it('oferece os campos do erro pela chave válida de cada captura', () => {
    const [captured, ...others] = offeredSteps({
      graph,
      declarations: SAMPLE_DECLARATIONS,
    });

    expect(others).toEqual([]);
    expect(captured).toMatchObject({ key: 'recusa', name: 'Recusa' });
    expect(captured.data.map((data) => data.key)).toEqual([
      'motivo',
      'valor',
      'urgente',
      'em',
      'origem',
    ]);
    expect(captured.data.at(-1)?.options).toEqual(['site', 'loja']);
    expect(takenDataKeys(graph).has('recusa')).toBe(true);
  });
});

describe('mensagem recebida no catálogo de dados', () => {
  const receive = (outputKey?: string, messageRef = 'm-pedido') => ({
    nodes: [
      block({
        id: 'receber',
        type: 'receive-task',
        data: { label: 'Receber', messageRef, outputKey },
      }),
    ],
    edges: [],
  });
  const offered = (outputKey?: string, messageRef?: string) =>
    offeredSteps({
      graph: receive(outputKey, messageRef),
      declarations: EVENT_DECLARATIONS,
    });

  it('oferece os campos da mensagem pela chave escrita na tarefa', () => {
    const [step] = offered('pedido');

    expect(step).toMatchObject({ key: 'pedido', name: 'Receber' });
    expect(step.data.map((data) => data.key)).toContain('motivo');
    expect(takenDataKeys(receive('pedido')).has('pedido')).toBe(true);
  });

  it('não oferece nada sem a chave ou com a chave fora do formato', () => {
    expect(offered()).toEqual([]);
    expect(offered('Ruim')).toEqual([]);
  });

  it('oferece a chave sem campos quando a mensagem não existe', () => {
    expect(offered('pedido', 'sumiu')).toMatchObject([
      { key: 'pedido', data: [] },
    ]);
  });
});

describe('cópia de um evento de erro', () => {
  it('dá ids novos às definições contidas e aponta a captura para eles', () => {
    const clip = copySelection({
      nodes: [{ ...boundary, selected: true }],
      edges: [],
    });
    if (clip === null) {
      throw new Error('trecho vazio');
    }

    const result = pasteClip({ graph, clip, createId: sequentialIds() });
    const copy = result.nodes.at(-1)?.data;

    const ids = copy?.eventDefinitions?.map((definition) => definition.id);
    expect(ids).not.toContain('d-1');
    expect(copy?.eventOutputs?.[0].definitionId).toBe(ids?.[0]);
    expect(copy?.eventOutputs?.at(-1)?.definitionId).toBe('sumiu');
    expect(copy?.eventDefinitionRefs).toEqual(['r-1']);
  });
});

describe('rascunho com definições', () => {
  it('grava e lê as definições e os campos do evento', () => {
    const text = serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph,
      declarations: SAMPLE_DECLARATIONS,
    });

    const parsed = parseDocument(text);

    expect(parsed?.adjusted).toBe(0);
    expect(parsed?.document.declarations).toEqual(SAMPLE_DECLARATIONS);
    expect(parsed?.document.graph.nodes[0].data).toMatchObject({
      eventDefinitions: boundary.data.eventDefinitions,
      eventDefinitionRefs: ['r-1'],
      eventOutputs: boundary.data.eventOutputs,
    });
  });

  it('grava e lê a mensagem e os campos das tarefas dela', () => {
    const send = block({
      id: 'enviar',
      type: 'send-message',
      data: {
        label: 'Enviar',
        messageRef: 'm-pedido',
        inputMappings: [{ id: 'i-1', key: 'motivo', expression: '"x"' }],
      },
    });
    const receive = block({
      id: 'receber',
      type: 'receive-task',
      data: {
        label: 'Receber',
        messageRef: 'm-pedido',
        outputKey: 'pedido',
      },
    });

    const parsed = parseDocument(
      serializeDocument({
        version: DOCUMENT_VERSION,
        lanes: [],
        graph: { nodes: [send, receive], edges: [] },
        declarations: EVENT_DECLARATIONS,
      }),
    );

    expect(parsed?.adjusted).toBe(0);
    expect(parsed?.document.declarations).toEqual(EVENT_DECLARATIONS);
    expect(parsed?.document.graph.nodes.map((node) => node.data)).toEqual([
      send.data,
      receive.data,
    ]);
  });

  it('não grava as definições vazias', () => {
    const text = serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph,
      declarations: {
        itemDefinitions: [],
        errors: [],
        escalations: [],
        signals: [],
        messages: [],
        correlationProperties: [],
        correlationKeys: [],
        correlationSubscriptions: [],
        eventDefinitions: [],
        interfaces: [],
        supportedInterfaceRefs: [],
        endPoints: [],
        serviceContracts: [],
      },
    });

    expect(text).not.toContain('"declarations"');
  });
});
