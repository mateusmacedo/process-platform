import { DOCUMENT_VERSION, type ProcessDocument } from '../model/document';
import { block, link } from '../model/test-graph';
import { describedLevel } from './described-level';
import { editorDocumentOf } from './use-apply-proposal';

const stacked = {
  nodes: [
    block({ id: 'split', type: 'decision' }),
    {
      ...block({ id: 'sign-off', type: 'task' }),
      position: { x: 0, y: 160 },
    },
    { ...block({ id: 'buy', type: 'task' }), position: { x: 0, y: 320 } },
  ],
  edges: [
    link({ source: 'split', target: 'sign-off', sourceHandle: 'yes' }),
    link({ source: 'split', target: 'buy', sourceHandle: 'no' }),
    link({ source: 'sign-off', target: 'buy' }),
  ],
};

const blank: ProcessDocument = {
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: { nodes: [], edges: [] },
};
const proposed: ProcessDocument = { ...blank, graph: stacked };
const place = describedLevel([]);

const columnsOf = (document: ReturnType<typeof place>) =>
  document.graph.nodes.map((node) => node.position.x);

describe('describedLevel', () => {
  it('organiza a proposta aplicada num desenho vazio', () => {
    const current = editorDocumentOf({ proposed: blank });

    const [split, signOff] = columnsOf(place({ current, proposed }));

    expect(signOff).not.toBe(split);
  });

  it('não move nada quando o desenho já tinha blocos', () => {
    const current = editorDocumentOf({ proposed });

    expect(columnsOf(place({ current, proposed }))).toEqual([0, 0, 0]);
  });
});
