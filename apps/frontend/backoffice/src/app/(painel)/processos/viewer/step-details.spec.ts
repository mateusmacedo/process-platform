import { block, decisionBranches, link } from '../model/test-graph';
import { edgeDisplays, toProcessGraph } from '../process-graph';
import type { RunMark } from './run-marks';
import {
  blockInfoOf,
  locateStep,
  type StepDetails,
  touchedSteps,
} from './step-details';

function detail(overrides: Partial<StepDetails>): StepDetails {
  return { stepRef: 'x', name: 'X', entries: [], events: [], ...overrides };
}

describe('touchedSteps', () => {
  it('lista só as etapas com estado, dado ou registro, na ordem dos detalhes', () => {
    const details = new Map<string, StepDetails>([
      ['start', detail({ stepRef: 'start', state: 'done' })],
      [
        'a',
        detail({ stepRef: 'a', entries: [{ label: 'volumes', value: '3' }] }),
      ],
      [
        'r',
        detail({
          stepRef: 'r',
          events: [{ at: '', kind: 'rule', label: 'R', stepRef: 'r' }],
        }),
      ],
      ['b', detail({ stepRef: 'b' })],
    ]);

    const touched = touchedSteps(details);

    expect(touched.map((step) => step.stepRef)).toEqual(['start', 'a', 'r']);
  });
});

describe('locateStep', () => {
  it('separa o endereço da etapa nos subprocessos a abrir e no bloco dela', () => {
    expect(locateStep('review')).toEqual({ path: [], nodeId: 'review' });
    expect(locateStep('payment/pay-check')).toEqual({
      path: ['payment'],
      nodeId: 'pay-check',
    });
  });
});

describe('blockInfoOf', () => {
  const yes = link({ source: 'choice', target: 'review', sourceHandle: 'yes' });
  const no = link({ source: 'choice', target: 'done', sourceHandle: 'no' });
  const next = link({ source: 'review', target: 'done' });
  const level = toProcessGraph({
    nodes: [
      block({
        id: 'choice',
        type: 'decision',
        data: { label: 'Aprovado?', branches: decisionBranches },
      }),
      block({ id: 'review', type: 'task', data: { label: 'Analisar' } }),
      block({ id: 'done', type: 'end', data: { label: '' } }),
    ],
    edges: [yes, no, next],
  });
  const marks = {
    nodes: new Map<string, RunMark>([['review', 'active']]),
    takenEdges: new Set([yes.id]),
  };
  const displays = edgeDisplays(level);

  it('diz quem é o bloco, o estado dele e as ligações que chegam e saem', () => {
    const info = blockInfoOf({ level, nodeId: 'review', marks, displays });

    expect(info).toMatchObject({
      name: 'Analisar',
      kindLabel: 'Etapa',
      mark: 'active',
    });
    expect(info?.incoming).toEqual([
      {
        edgeId: yes.id,
        nodeId: 'choice',
        name: 'Aprovado?',
        label: 'Sim',
        taken: true,
      },
    ]);
    expect(info?.outgoing).toEqual([
      { edgeId: next.id, nodeId: 'done', name: 'Fim', label: '', taken: false },
    ]);
  });

  it('nomeia cada saída da decisão pelo ramo', () => {
    const info = blockInfoOf({ level, nodeId: 'choice', marks, displays });

    expect(info?.outgoing.map((connection) => connection.label)).toEqual([
      'Sim',
      'Não',
    ]);
    expect(info?.mark).toBeUndefined();
  });

  it('não devolve nada para um bloco que não está no nível', () => {
    expect(
      blockInfoOf({ level, nodeId: 'x', marks, displays }),
    ).toBeUndefined();
  });

  it('deixa sem dona e sem exceções o bloco que não tem nenhuma das duas', () => {
    const info = blockInfoOf({ level, nodeId: 'review', marks, displays });

    expect(info?.owner).toBeUndefined();
    expect(info?.exceptions).toEqual([]);
  });
});

describe('blockInfoOf com exceções presas', () => {
  const escalate = link({ source: 'late', target: 'boss' });
  const level = toProcessGraph({
    nodes: [
      block({ id: 'approve', type: 'approval', data: { label: 'Aprovar' } }),
      {
        ...block({
          id: 'late',
          type: 'exception',
          data: {
            label: 'Sem resposta',
            exceptionTrigger: 'timeout',
            timeout: { amount: 3, unit: 'days' },
          },
        }),
        parentId: 'approve',
        position: { x: 100, y: 44 },
      },
      {
        ...block({ id: 'broken', type: 'exception', data: { label: 'Falha' } }),
        parentId: 'approve',
        position: { x: 60, y: 44 },
      },
      block({ id: 'boss', type: 'task', data: { label: 'Escalar' } }),
    ],
    edges: [escalate],
  });
  const marks = {
    nodes: new Map<string, RunMark>([['late', 'raised']]),
    takenEdges: new Set([escalate.id]),
  };
  const displays = edgeDisplays(level);

  it('lista as exceções da etapa com o gatilho, se foram acionadas e para onde levam', () => {
    const info = blockInfoOf({ level, nodeId: 'approve', marks, displays });

    expect(info?.exceptions).toEqual([
      {
        nodeId: 'late',
        name: 'Sem resposta',
        trigger: 'Tempo esgotado, após 3 dias',
        raised: true,
        leadsTo: ['Escalar'],
      },
      {
        nodeId: 'broken',
        name: 'Falha',
        trigger: 'Erro técnico',
        raised: false,
        leadsTo: [],
      },
    ]);
    expect(info?.owner).toBeUndefined();
  });

  it('diz a etapa a que a exceção selecionada está presa', () => {
    const info = blockInfoOf({ level, nodeId: 'late', marks, displays });

    expect(info?.owner).toEqual({ nodeId: 'approve', name: 'Aprovar' });
    expect(info?.exceptions).toEqual([]);
    expect(info?.mark).toBe('raised');
  });

  it('deixa sem dona a exceção solta e a que aponta para uma etapa fora do nível', () => {
    const loose = toProcessGraph({
      nodes: [
        block({ id: 'loose', type: 'exception' }),
        { ...block({ id: 'orphan', type: 'exception' }), parentId: 'gone' },
      ],
      edges: [],
    });
    const unmarked = {
      nodes: new Map<string, RunMark>(),
      takenEdges: new Set<string>(),
    };
    const common = { level: loose, marks: unmarked, displays: new Map() };

    expect(blockInfoOf({ ...common, nodeId: 'loose' })?.owner).toBeUndefined();
    expect(blockInfoOf({ ...common, nodeId: 'orphan' })?.owner).toBeUndefined();
  });
});
