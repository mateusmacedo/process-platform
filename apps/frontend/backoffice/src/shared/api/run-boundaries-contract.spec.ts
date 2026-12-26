import { toRunBoundary } from './run-boundaries-contract';

const TIMER = {
  step: 'sub/review',
  id: 'late',
  name: 'Passou de dois dias',
  trigger: 'timer',
  interrupting: false,
  dueAt: '2026-12-12T09:00:00.000Z',
  occurrence: 2,
  occurrences: 5,
};

describe('toRunBoundary', () => {
  it('lê o evento de tempo com o vencimento e a repetição', () => {
    expect(toRunBoundary(TIMER)).toEqual(TIMER);
  });

  it('lê o evento sem nome, sem vencimento e sem repetição', () => {
    const boundary = toRunBoundary({
      step: 'review',
      id: 'stop',
      name: '',
      trigger: 'message',
      interrupting: true,
      dueAt: null,
      occurrence: null,
      occurrences: null,
    });

    expect(boundary).toEqual({
      step: 'review',
      id: 'stop',
      name: '',
      trigger: 'message',
      interrupting: true,
      dueAt: undefined,
      occurrence: undefined,
      occurrences: undefined,
    });
  });

  it('mantém o evento de gatilho que o painel não conhece', () => {
    const boundary = toRunBoundary({ ...TIMER, trigger: 'conditional' });

    expect(boundary?.name).toBe('Passou de dois dias');
    expect(boundary?.trigger).toBeUndefined();
  });

  it.each([
    ['um valor que não é objeto', 'late'],
    ['o evento sem a etapa', { ...TIMER, step: '' }],
    ['o evento sem o id', { ...TIMER, id: undefined }],
    ['o evento que não diz se interrompe', { ...TIMER, interrupting: null }],
  ])('recusa %s', (_case, value) => {
    expect(toRunBoundary(value)).toBeNull();
  });
});
