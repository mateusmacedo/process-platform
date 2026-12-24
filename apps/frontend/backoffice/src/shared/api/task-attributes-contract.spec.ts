import {
  DEFAULT_PRIORITY,
  isTaskPriority,
  toTaskAttributes,
} from './task-attributes-contract';

const ATTRIBUTES = {
  priority: 0,
  activityState: 'active',
  actualOwner: 'p-1',
};

describe('isTaskPriority', () => {
  it('aceita os inteiros de 0 a 10', () => {
    expect([0, 5, 10].every(isTaskPriority)).toBe(true);
  });

  it.each([-1, 11, 2.5, '5', null, undefined])('recusa %s', (value) => {
    expect(isTaskPriority(value)).toBe(false);
  });
});

describe('toTaskAttributes', () => {
  it.each(['active', 'completed', 'terminated'])(
    'lê a prioridade, o estado %s e o dono efetivo',
    (activityState) => {
      const body = { ...ATTRIBUTES, activityState };

      expect(toTaskAttributes(body)).toEqual(body);
    },
  );

  it('lê sem dono a tarefa livre e com o dono fora do formato', () => {
    const free = toTaskAttributes({ ...ATTRIBUTES, actualOwner: null });
    const malformed = toTaskAttributes({ ...ATTRIBUTES, actualOwner: 7 });

    expect(free?.actualOwner).toBeNull();
    expect(malformed?.actualOwner).toBeNull();
  });

  it('lê como a padrão a prioridade ausente ou fora da escala', () => {
    const missing = toTaskAttributes({ ...ATTRIBUTES, priority: undefined });
    const outside = toTaskAttributes({ ...ATTRIBUTES, priority: 11 });

    expect(missing?.priority).toBe(DEFAULT_PRIORITY);
    expect(outside?.priority).toBe(DEFAULT_PRIORITY);
  });

  it('recusa o estado do ciclo de vida fora do contrato', () => {
    expect(
      toTaskAttributes({ ...ATTRIBUTES, activityState: 'perdida' }),
    ).toBeNull();
    expect(toTaskAttributes({ priority: 5, actualOwner: null })).toBeNull();
  });
});
