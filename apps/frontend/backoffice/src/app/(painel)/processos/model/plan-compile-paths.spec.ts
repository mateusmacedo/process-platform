import type { GraphEdge } from './blocks';
import { compilePlan } from './plan-compile';
import {
  compiled,
  drawing,
  exception,
  finance,
  purchaseStep,
  start,
  stepOf,
} from './plan-compile-test-kit';
import { block, decisionBranches, link } from './test-graph';

describe('compilePlan: desvios', () => {
  it('dá à Decisão uma saída por ramo, com condição, explicação e destino', () => {
    const yes = { id: 'yes', meaning: 'branch', label: 'Sim' };
    const no = { id: 'no', meaning: 'branch', label: 'Não' };

    expect(purchaseStep('approved')).toEqual({
      id: 'approved',
      key: 'approved',
      kind: 'decision',
      label: 'approved',
      defaultExitId: 'no',
      exits: [
        { ...yes, condition: 'valor <= 1000', to: 'payment' },
        { ...no, description: 'Acima do limite.', to: 'notify' },
      ],
    });
  });

  it('descarta o caminho padrão que não é mais um ramo', () => {
    const data = { branches: decisionBranches, defaultBranchId: 'gone' };

    const step = compiled(block({ id: 'a', type: 'decision', data }));

    expect(step?.defaultExitId).toBeUndefined();
  });

  it('deixa a Decisão sem ramos sem saída nenhuma', () => {
    expect(compiled(block({ id: 'a', type: 'decision' }))?.exits).toEqual([]);
  });

  it('leva o caminho padrão da Decisão inclusiva', () => {
    const data = { branches: decisionBranches, defaultBranchId: 'yes' };

    const step = compiled(block({ id: 'a', type: 'inclusive-split', data }));

    expect(step?.defaultExitId).toBe('yes');
  });

  it('dá à Abertura paralela uma saída por ramo, sem caminho padrão', () => {
    const data = { branches: decisionBranches, defaultBranchId: 'yes' };

    expect(compiled(block({ id: 'a', type: 'parallel-split', data }))).toEqual({
      id: 'a',
      kind: 'parallel-split',
      label: 'a',
      exits: [
        { id: 'yes', meaning: 'branch', label: 'Sim' },
        { id: 'no', meaning: 'branch', label: 'Não' },
      ],
    });
  });

  it.each(['merge', 'inclusive-join', 'parallel-join'] as const)(
    'dá a %s uma saída única de sequência',
    (kind) => {
      const nodes = [
        block({ id: 'a', type: kind }),
        block({ id: 'b', type: 'task' }),
      ];
      const edges = [link({ source: 'a', target: 'b' })];

      expect(stepOf({ id: 'a', nodes, edges })).toEqual({
        id: 'a',
        kind,
        label: 'a',
        exits: [{ id: 'out', meaning: 'next', to: 'b' }],
      });
    },
  );
});

describe('compilePlan: saídas', () => {
  const task = block({ id: 'a', type: 'task' });
  const next = block({ id: 'b', type: 'task' });

  it('deixa sem destino a saída que não tem conexão', () => {
    expect(compiled(task)?.exits).toEqual([{ id: 'out', meaning: 'next' }]);
  });

  it('deixa sem destino a conexão que leva a um bloco que não existe', () => {
    const edges = [link({ source: 'a', target: 'gone' })];

    const step = stepOf({ id: 'a', nodes: [task], edges });

    expect(step?.exits[0]?.to).toBeUndefined();
  });

  it('deixa sem destino a conexão que leva a um bloco que não é etapa', () => {
    const note = block({ id: 'note', type: 'annotation' });
    const edges = [link({ source: 'a', target: 'note' })];

    const step = stepOf({ id: 'a', nodes: [task, note], edges });

    expect(step?.exits[0]?.to).toBeUndefined();
  });

  it('conta a conexão sem ponto de saída como a da saída única', () => {
    const edge: GraphEdge = { id: 'a-b', source: 'a', target: 'b' };

    const step = stepOf({ id: 'a', nodes: [task, next], edges: [edge] });

    expect(step?.exits[0]?.to).toBe('b');
  });
});

describe('compilePlan: exceção', () => {
  const task = block({ id: 'task', type: 'automated-task' });
  const fallback = block({ id: 'fallback', type: 'task' });
  const failure = exception({ id: 'failure', parentId: 'task' });

  it('vira evento da etapa a que está presa, e não uma etapa', () => {
    const nodes = [task, failure, fallback];
    const edges = [link({ source: 'failure', target: 'fallback' })];
    const event = { id: 'failure', label: 'failure', trigger: 'error' };

    expect(stepOf({ id: 'task', nodes, edges })?.events).toEqual([
      { ...event, interrupting: true, to: 'fallback' },
    ]);
    expect(stepOf({ id: 'failure', nodes, edges })).toBeUndefined();
  });

  it('leva o tempo limite só quando o gatilho é tempo esgotado', () => {
    const timeout = { amount: 1, unit: 'hours' } as const;
    const byTime = exception({
      id: 'by-time',
      parentId: 'task',
      data: { exceptionTrigger: 'timeout', timeout },
    });
    const byError = exception({
      id: 'by-error',
      parentId: 'task',
      data: { exceptionTrigger: 'error', timeout },
    });

    const step = stepOf({ id: 'task', nodes: [task, byTime, byError] });

    expect(step?.events?.map((event) => event.timeout)).toEqual([
      timeout,
      undefined,
    ]);
  });

  it('fica só na etapa a que está presa', () => {
    const nodes = [task, failure, fallback];

    expect(stepOf({ id: 'fallback', nodes })?.events).toBeUndefined();
  });

  it('some do roteiro quando está presa a um bloco que não existe', () => {
    const loose = exception({ id: 'loose', parentId: 'gone' });

    const plan = compilePlan(drawing({ nodes: [start, task, loose] }));

    expect(plan.steps.map((step) => step.id)).toEqual(['start', 'task']);
    expect(plan.steps[1]?.events).toBeUndefined();
  });
});

describe('compilePlan: papel', () => {
  it('prefere o papel do bloco ao nome da raia', () => {
    const data = { role: 'Comprador', laneId: finance.id };
    const nodes = [block({ id: 'a', type: 'human-task', data })];

    expect(stepOf({ id: 'a', nodes, lanes: [finance] })?.role).toBe(
      'Comprador',
    );
  });

  it('usa o nome da raia quando o bloco não tem papel', () => {
    const nodes = [
      block({ id: 'a', type: 'task', data: { laneId: finance.id } }),
    ];

    expect(stepOf({ id: 'a', nodes, lanes: [finance] })?.role).toBe(
      'Financeiro',
    );
  });

  it('fica sem papel quando a raia do bloco não existe mais', () => {
    const nodes = [block({ id: 'a', type: 'task', data: { laneId: 'gone' } })];

    expect(stepOf({ id: 'a', nodes, lanes: [finance] })?.role).toBeUndefined();
  });
});
