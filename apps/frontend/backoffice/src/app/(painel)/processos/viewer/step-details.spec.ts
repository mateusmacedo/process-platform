import { DOCUMENTED_PURCHASE } from '../model/data-object-test-kit';
import { EMPTY_DECLARATIONS } from '../model/declarations';
import { block, decisionBranches, link } from '../model/test-graph';
import { edgeDisplays, toProcessGraph } from '../process-graph';
import type { RunMark } from './run-marks';
import {
  blockInfoOf,
  locateStep,
  type StepConnection,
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

describe('blockInfoOf com objetos de dados', () => {
  const level = toProcessGraph(DOCUMENTED_PURCHASE);
  const common = {
    level,
    marks: { nodes: new Map<string, RunMark>(), takenEdges: new Set<string>() },
    displays: edgeDisplays(level),
  };
  const namesOf = (list: readonly StepConnection[] | undefined) =>
    list?.map((connection) => connection.name);

  it('separa o que a etapa lê e grava dos caminhos que chegam e saem', () => {
    const info = blockInfoOf({ ...common, nodeId: 'pay' });

    expect(info?.outOfFlow).toBe(false);
    expect(namesOf(info?.incoming)).toEqual(['Aprovar']);
    expect(namesOf(info?.outgoing)).toEqual(['Fim']);
    expect(namesOf(info?.reads)).toEqual(['Pedido']);
    expect(namesOf(info?.writes)).toEqual(['Recibos']);
  });

  it('diz do objeto quem o lê e quem o grava, fora do fluxo', () => {
    const info = blockInfoOf({ ...common, nodeId: 'order' });

    expect(info?.outOfFlow).toBe(true);
    expect(info?.incoming).toEqual([]);
    expect(info?.outgoing).toEqual([]);
    expect(namesOf(info?.reads)).toEqual(['Conferir', 'Pagar']);
    expect(namesOf(info?.writes)).toEqual(['Início', 'Aprovar']);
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
            eventDefinitions: [{ id: 'd', type: 'timer', timeDuration: 'P3D' }],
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
        trigger: 'Tempo: após 3 dias',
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

describe('blockInfoOf com espera de tempo', () => {
  const timer = {
    id: 'd-1',
    type: 'timer' as const,
    timeDuration: 'P2D',
  };
  const level = toProcessGraph({
    nodes: [
      block({ id: 'pause', type: 'timer' }),
      block({
        id: 'timed',
        type: 'wait-event',
        data: { eventDefinitions: [timer] },
      }),
      block({
        id: 'shared',
        type: 'wait-event',
        data: { eventDefinitionRefs: ['d-1'] },
      }),
      block({
        id: 'signal',
        type: 'wait-event',
        data: { eventDefinitions: [{ id: 'd-2', type: 'signal' }] },
      }),
      block({ id: 'review', type: 'task' }),
    ],
    edges: [],
  });
  const common = {
    level,
    marks: {
      nodes: new Map<string, RunMark>(),
      takenEdges: new Set<string>(),
    },
    displays: new Map(),
  };

  it.each([
    ['pause', true],
    ['timed', true],
    ['signal', false],
    ['review', false],
  ])('diz se o bloco "%s" espera um tempo: %s', (nodeId, timed) => {
    expect(blockInfoOf({ ...common, nodeId })?.timed).toBe(timed);
  });

  it('acha o tempo na definição reutilizável das declarações', () => {
    const declarations = { ...EMPTY_DECLARATIONS, eventDefinitions: [timer] };

    expect(
      blockInfoOf({ ...common, nodeId: 'shared', declarations })?.timed,
    ).toBe(true);
    expect(blockInfoOf({ ...common, nodeId: 'shared' })?.timed).toBe(false);
  });
});
