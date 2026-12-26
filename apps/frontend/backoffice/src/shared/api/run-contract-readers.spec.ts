import { toRun } from './run-contract-readers';

const RUN_BODY = {
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  processName: 'Compras',
  bindingKey: 'compras',
  bindingVersion: 1,
  milestones: ['Em análise'],
  trigger: 'manual',
  startedBy: 'person-1',
  startedAt: '2026-12-10T09:00:00Z',
  lifecycle: 'active',
  activations: [],
  pending: null,
  closing: null,
};

describe('toRun', () => {
  it('aceita a execução iniciada por automação', () => {
    expect(toRun({ ...RUN_BODY, trigger: 'automation' })?.trigger).toBe(
      'automation',
    );
  });

  it('recusa o gatilho que o serviço não conhece', () => {
    expect(toRun({ ...RUN_BODY, trigger: 'timer' })).toBeNull();
  });

  it('aceita a causa migrated do encerramento, sem zerar o encerramento', () => {
    const run = toRun({
      ...RUN_BODY,
      lifecycle: 'closed',
      closing: {
        cause: 'migrated',
        outcome: null,
        reason: null,
        closedAt: '2026-12-19T10:00:00Z',
      },
    });
    expect(run?.closing?.cause).toBe('migrated');
  });

  it('lê a execução de origem e a de destino da migração', () => {
    const run = toRun({
      ...RUN_BODY,
      migratedFrom: 'run-0',
      migratedTo: 'run-2',
    });
    expect(run?.migratedFrom).toBe('run-0');
    expect(run?.migratedTo).toBe('run-2');
  });

  it('deixa a origem e o destino vazios quando o serviço não os manda', () => {
    const run = toRun(RUN_BODY);
    expect(run?.migratedFrom).toBeNull();
    expect(run?.migratedTo).toBeNull();
  });
});

describe('toRun: eventos de borda', () => {
  const LATE = {
    step: 'review',
    id: 'late',
    name: 'Passou de dois dias',
    trigger: 'timer',
    interrupting: false,
    dueAt: '2026-12-12T09:00:00Z',
  };
  const REVIEW = {
    activationId: 'token-1',
    step: 'review',
    stepName: 'Analisar',
    waiting: 'person',
  };

  it('lê os armados na etapa em curso e no subprocesso desenhado por dentro', () => {
    const run = toRun({
      ...RUN_BODY,
      activations: [{ ...REVIEW, boundaries: [LATE] }],
      blockBoundaries: [{ ...LATE, step: 'sub' }],
    });

    expect(run?.activations[0].boundaries).toMatchObject([LATE]);
    expect(run?.blockBoundaries).toMatchObject([{ ...LATE, step: 'sub' }]);
  });

  it('lê a execução do serviço que ainda não os informa', () => {
    const run = toRun({ ...RUN_BODY, activations: [REVIEW] });

    expect(run?.activations[0].boundaries).toEqual([]);
    expect(run?.blockBoundaries).toEqual([]);
  });

  it('recusa a execução com um evento de borda fora do formato', () => {
    const broken = { ...LATE, interrupting: 'sim' };

    expect(toRun({ ...RUN_BODY, blockBoundaries: [broken] })).toBeNull();
    expect(
      toRun({
        ...RUN_BODY,
        activations: [{ ...REVIEW, boundaries: [broken] }],
      }),
    ).toBeNull();
  });
});

describe('toRun: encerramento por término', () => {
  const closedWith = (termination: unknown) =>
    toRun({
      ...RUN_BODY,
      lifecycle: 'closed',
      closing: {
        cause: 'completed',
        outcome: { kind: 'other', label: 'Recusado' },
        reason: null,
        closedAt: '2026-12-10T10:00:00Z',
        termination,
      },
    })?.closing;

  it('lê o Fim com término que encerrou a execução', () => {
    const termination = { step: 'fim', name: 'Pedido recusado' };

    expect(closedWith(termination)?.termination).toEqual(termination);
    expect(closedWith({ step: 'fim' })?.termination?.name).toBe('fim');
  });

  it('aceita o encerramento sem término', () => {
    expect(closedWith(null)?.cause).toBe('completed');
    expect(closedWith(null)?.termination).toBeUndefined();
    expect(closedWith({ name: 'Sem endereço' })?.termination).toBeUndefined();
  });
});
