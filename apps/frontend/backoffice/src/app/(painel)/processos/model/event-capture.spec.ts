/** O que os eventos de erro mudam no catálogo de dados, na cópia e na gravação do rascunho. */
import { copySelection, pasteClip } from './clipboard';
import { offeredSteps, takenDataKeys } from './data-catalog';
import { SAMPLE_DECLARATIONS } from './declarations-test-kit';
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
        eventDefinitions: [],
      },
    });

    expect(text).not.toContain('"declarations"');
  });
});
