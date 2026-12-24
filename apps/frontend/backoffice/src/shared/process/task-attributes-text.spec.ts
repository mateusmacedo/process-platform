import type { TaskActivityState } from '@/shared/api/task-attributes-contract';

import { activityStateText, priorityText } from './task-attributes-text';

describe('priorityText', () => {
  it('diz o que significam as pontas da escala e o padrão', () => {
    expect(priorityText(0)).toBe('0 (a mais alta)');
    expect(priorityText(5)).toBe('5 (padrão)');
    expect(priorityText(10)).toBe('10 (a mais baixa)');
  });

  it('mostra só o número nas demais', () => {
    expect(priorityText(3)).toBe('3');
  });
});

describe('activityStateText', () => {
  it.each<[TaskActivityState, string]>([
    ['active', 'Ativa'],
    ['completed', 'Concluída'],
    ['terminated', 'Encerrada'],
  ])('traduz %s para "%s"', (state, text) => {
    expect(activityStateText(state)).toBe(text);
  });
});
