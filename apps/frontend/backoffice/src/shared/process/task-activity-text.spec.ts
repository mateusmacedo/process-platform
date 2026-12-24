import type { ActivityEntryData } from '@/shared/api/card-extras-contract';

import { isSystemActor, taskActivityText } from './task-activity-text';

function entryOf(type: string): ActivityEntryData {
  return {
    eventId: 'e-1',
    type,
    occurredAt: '2026-12-10T09:30:00Z',
    actor: 'system',
    correlationId: 'c-1',
    causationId: null,
    body: {},
  };
}

describe('taskActivityText', () => {
  it('marca a decisão que passou sem conferir um campo na API', () => {
    const decided = entryOf('task.decided.v1');

    expect(
      taskActivityText({ ...decided, body: { uncheckedFields: ['f-1'] } }),
    ).toBe('Tarefa decidida. Não conferido na API');
    expect(
      taskActivityText({ ...decided, body: { uncheckedFields: [] } }),
    ).toBe('Tarefa decidida');
  });

  it('diz para qual prioridade a tarefa mudou', () => {
    const prioritized = entryOf('task.prioritized.v1');

    expect(taskActivityText({ ...prioritized, body: { priority: 0 } })).toBe(
      'Prioridade alterada para 0 (a mais alta)',
    );
  });

  it('diz com qual prioridade a tarefa veio da execução migrada', () => {
    const inherited = entryOf('task.inherited.v1');

    expect(taskActivityText({ ...inherited, body: { priority: 1 } })).toBe(
      'Tarefa herdada da execução migrada, com prioridade 1',
    );
  });

  it.each([
    ['task.opened.v1', 'Tarefa aberta'],
    ['task.assigned.v1', 'Responsável definido'],
    ['task.claimed.v1', 'Tarefa assumida'],
    ['task.unclaimed.v1', 'Tarefa devolvida'],
    ['task.released.v1', 'Tarefa liberada depois do bloqueio'],
    ['task.blocked.v1', 'Tarefa bloqueada'],
    ['task.decided.v1', 'Tarefa decidida'],
    ['task.expired.v1', 'Prazo vencido'],
    ['task.reopened.v1', 'Tarefa reaberta'],
    ['task.superseded.v1', 'Tarefa substituída'],
    ['task.closed.v1', 'Tarefa encerrada'],
    ['task.prioritized.v1', 'Prioridade alterada'],
    ['task.inherited.v1', 'Tarefa herdada da execução migrada'],
  ])('traduz %s para "%s"', (type, text) => {
    expect(taskActivityText(entryOf(type))).toBe(text);
  });

  it('usa o texto genérico para o tipo que o painel não conhece', () => {
    expect(taskActivityText(entryOf('task.novo.v1'))).toBe(
      'Registro da tarefa',
    );
  });
});

describe('isSystemActor', () => {
  it('reconhece o ator do sistema', () => {
    expect(isSystemActor('system')).toBe(true);
    expect(isSystemActor('p-1')).toBe(false);
  });
});
