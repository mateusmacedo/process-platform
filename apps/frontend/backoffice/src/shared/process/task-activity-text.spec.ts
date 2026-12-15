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
