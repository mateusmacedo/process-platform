import { render, screen, waitFor, within } from '@testing-library/react';

import { memoryDraftStore } from '../memory-draft-store-test-kit';
import { parseDocument, serializeDocument } from '../model/draft';
import { sampleProcess } from '../model/sample-process';
import { ProcessEditor } from '../process-editor';
import { mockReactFlow } from '../react-flow-test-setup';

mockReactFlow();

const POSITIONS = {
  start: { x: 240, y: 0 },
  check: { x: 200, y: 120 },
  high: { x: 200, y: 300 },
  wait: { x: 0, y: 480 },
  end: { x: 240, y: 660 },
} as const;

/** Um rascunho como o editor o gravava quando todo bloco era um cartão. */
const SAVED = JSON.stringify({
  version: 2,
  lanes: [],
  graph: {
    nodes: [
      {
        id: 'start',
        type: 'start',
        position: POSITIONS.start,
        data: { label: 'Início', trigger: 'manual' },
      },
      {
        id: 'check',
        type: 'human-task',
        position: POSITIONS.check,
        data: { label: 'Conferir pedido', role: 'Compras' },
      },
      {
        id: 'high',
        type: 'decision',
        position: POSITIONS.high,
        data: {
          label: 'Valor alto?',
          branches: [
            { id: 'yes', label: 'Sim' },
            { id: 'no', label: 'Não' },
          ],
        },
      },
      {
        id: 'wait',
        type: 'timer',
        position: POSITIONS.wait,
        data: { label: 'Esperar', duration: { amount: 2, unit: 'days' } },
      },
      {
        id: 'end',
        type: 'end',
        position: POSITIONS.end,
        data: { label: 'Fim', outcome: 'completed' },
      },
    ],
    edges: [
      {
        id: 'high-yes-wait',
        source: 'high',
        target: 'wait',
        sourceHandle: 'yes',
        targetHandle: 'in',
        data: { anchors: { source: { side: 'left', at: 0.5 } } },
      },
    ],
  },
});

/** Onde o React Flow pôs o bloco; o jsdom omite o segundo valor do `translate` quando ele é zero. */
function placeOf(block: HTMLElement | null) {
  const numbers = block?.style.transform.match(/-?\d+(\.\d+)?/g) ?? [];
  const [x = 0, y = 0] = numbers.map(Number);
  return { x, y };
}

interface SavedDrawing {
  readonly graph: { readonly nodes: readonly { readonly id: string }[] };
}

/** O mesmo desenho, com os dois dias do Temporizador escritos como definição de tempo. */
function withTimerDefinition(saved: SavedDrawing): SavedDrawing {
  const nodes = saved.graph.nodes.map((node) =>
    node.id === 'wait'
      ? {
          ...node,
          data: {
            label: 'Esperar',
            eventDefinitions: [
              { id: 'wait-timer', type: 'timer', timeDuration: 'P2D' },
            ],
          },
        }
      : node,
  );
  return { ...saved, graph: { ...saved.graph, nodes } };
}

describe('desenho gravado antes das formas do BPMN', () => {
  it('é lido sem ajuste e escrito com o mesmo conteúdo, e o tempo antigo vira a definição equivalente', () => {
    const reading = parseDocument(SAVED);
    if (reading === null) {
      throw new Error('O rascunho gravado não foi lido.');
    }

    expect(reading.adjusted).toBe(0);
    expect(JSON.parse(serializeDocument(reading.document))).toEqual(
      withTimerDefinition(JSON.parse(SAVED)),
    );
  });

  it('abre sem alteração a salvar, com cada bloco na posição gravada', async () => {
    const store = memoryDraftStore(SAVED);
    render(<ProcessEditor initial={sampleProcess} store={store} />);
    const canvas = screen.getByLabelText('Canvas do processo');
    await within(canvas).findByText('Valor alto?');

    for (const [id, { x, y }] of Object.entries(POSITIONS)) {
      const block = canvas.querySelector<HTMLElement>(
        `.react-flow__node[data-id="${id}"]`,
      );
      await waitFor(() => expect(block?.style.visibility).toBe('visible'));
      expect(placeOf(block)).toEqual({ x, y });
    }
    expect(
      screen.getByText('Rascunho salvo no servidor.', { selector: 'output' }),
    ).toBeTruthy();
    expect(store.saved).toBe(SAVED);
  });
});
