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
