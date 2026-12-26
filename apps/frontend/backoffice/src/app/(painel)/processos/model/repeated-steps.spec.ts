import type { BlockData, Graph } from './blocks';
import { copySelection, pasteClip } from './clipboard';
import { conversionReport, convertBlock } from './conversion';
import { updateBlockData } from './editing';
import { outputPorts } from './ports';
import { canRepeat, isRepeated } from './repeated-steps';
import type { StepRepetition } from './repetition';
import { block, link, sequentialIds } from './test-graph';

const repetition: StepRepetition = {
  mode: 'sequential',
  source: { kind: 'candidates' },
  completionCondition:
    'size(etapas.diretoria.saida.filter(s, s == "Aprovado")) >= 2',
};

const DUE = { amount: 1, unit: 'days' } as const;

/** Uma aprovação com prazo e as três saídas ligadas. */
function approvalGraph(data: Partial<BlockData> = {}): Graph {
  return {
    nodes: [
      block({
        id: 'board',
        type: 'approval',
        data: { label: 'Diretoria', dueIn: DUE, ...data },
      }),
      block({ id: 'yes', type: 'end' }),
      block({ id: 'no', type: 'end' }),
      block({ id: 'late', type: 'end' }),
    ],
    edges: [
      link({ source: 'board', target: 'yes', sourceHandle: 'approved' }),
      link({ source: 'board', target: 'no', sourceHandle: 'rejected' }),
      link({ source: 'board', target: 'late', sourceHandle: 'expired' }),
    ],
  };
}

describe('etapa que se repete', () => {
  it('só existe na tarefa de pessoa e na aprovação', () => {
    expect(canRepeat('human-task')).toBe(true);
    expect(canRepeat('approval')).toBe(true);
    expect(canRepeat('task')).toBe(false);
    expect(
      isRepeated(block({ id: 't', type: 'task', data: { repetition } })),
    ).toBe(false);
    expect(isRepeated(block({ id: 't', type: 'human-task' }))).toBe(false);
  });

  it.each(['human-task', 'approval'])(
    'tem uma saída só em %s, mesmo com prazo',
    (type) => {
      const step = block({ id: 's', type, data: { dueIn: DUE, repetition } });

      expect(outputPorts(step)).toEqual([{ id: 'out', meaning: 'next' }]);
    },
  );

  it('perde as conexões das saídas que deixam de existir ao começar a se repetir', () => {
    const result = updateBlockData({
      graph: approvalGraph(),
      nodeId: 'board',
      patch: { repetition },
    });

    expect(result.edges).toEqual([]);
  });

  it('ganha de volta as saídas da aprovação ao deixar de se repetir', () => {
    const [board] = updateBlockData({
      graph: approvalGraph({ repetition }),
      nodeId: 'board',
      patch: { repetition: undefined },
    }).nodes;
    if (board === undefined) {
      throw new Error('bloco ausente');
    }

    expect(outputPorts(board).map(({ id }) => id)).toEqual([
      'approved',
      'rejected',
      'expired',
    ]);
  });

  it('leva a repetição na cópia, com a condição como foi escrita', () => {
    const graph = approvalGraph({ repetition });
    const selected = {
      nodes: graph.nodes.map((node) => ({
        ...node,
        selected: node.id === 'board',
      })),
      edges: [],
    };
    const clip = copySelection(selected);
    if (clip === null) {
      throw new Error('trecho vazio');
    }
    const pasted = pasteClip({ graph, clip, createId: sequentialIds() });

    expect(
      pasted.nodes.find((node) => node.id === 'copy-1')?.data.repetition,
    ).toEqual(repetition);
  });

  it('mantém a repetição ao virar tarefa de pessoa e avisa a perda nos outros tipos', () => {
    const graph = approvalGraph({ repetition });
    const converted = convertBlock({
      graph,
      nodeId: 'board',
      to: 'human-task',
    });

    expect(converted.nodes[0]?.data.repetition).toEqual(repetition);
    expect(
      conversionReport({ graph, nodeId: 'board', to: 'task' }).lostFields,
    ).toContain('Repetir esta etapa');
  });
});
