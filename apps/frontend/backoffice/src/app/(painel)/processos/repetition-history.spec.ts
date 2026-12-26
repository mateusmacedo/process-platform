import { act, renderHook } from '@testing-library/react';

import type { Graph } from './model/blocks';
import { NEW_REPETITION } from './model/repetition';
import { block, link, sequentialIds } from './model/test-graph';
import { useProcessEditor } from './use-process-editor';

const approval: Graph = {
  nodes: [
    block({ id: 'board', type: 'approval', data: { label: 'Diretoria' } }),
    block({ id: 'yes', type: 'end' }),
    block({ id: 'no', type: 'end' }),
  ],
  edges: [
    link({ source: 'board', target: 'yes', sourceHandle: 'approved' }),
    link({ source: 'board', target: 'no', sourceHandle: 'rejected' }),
  ],
};

describe('desfazer da repetição', () => {
  it('devolve num passo só as conexões que saíram ao ligar a repetição', () => {
    const createId = sequentialIds();
    const { result } = renderHook(() =>
      useProcessEditor({ initial: approval, createId }),
    );
    act(() =>
      result.current.updateBlock({
        nodeId: 'board',
        patch: { repetition: NEW_REPETITION },
        typing: null,
      }),
    );
    expect(result.current.graph.edges).toEqual([]);

    act(() => result.current.undo());

    expect(result.current.graph.nodes[0]?.data.repetition).toBeUndefined();
    expect(result.current.graph.edges.map(({ id }) => id)).toEqual([
      'board-approved-yes',
      'board-rejected-no',
    ]);

    act(() => result.current.redo());

    expect(result.current.graph.nodes[0]?.data.repetition).toEqual(
      NEW_REPETITION,
    );
  });
});
