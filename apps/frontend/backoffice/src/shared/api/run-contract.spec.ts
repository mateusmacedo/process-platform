import { toRun } from './run-contract';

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
});
