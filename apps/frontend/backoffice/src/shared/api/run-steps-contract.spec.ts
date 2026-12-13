import { toRunStepStates } from './run-steps-contract';

describe('toRunStepStates', () => {
  it('lê o estado de cada etapa e as saídas percorridas, na ordem do run', () => {
    const steps = toRunStepStates({
      states: { start: 'done', 'sub/join': 'waiting', review: 'active' },
      takenExits: ['start:out', 'split:a'],
    });

    expect(steps?.states).toEqual(
      new Map([
        ['start', 'done'],
        ['sub/join', 'waiting'],
        ['review', 'active'],
      ]),
    );
    expect(steps?.takenExits).toEqual(new Set(['start:out', 'split:a']));
  });

  it('lê o andamento dos Laços e deixa de fora o fora do formato, sem derrubar o resto', () => {
    const steps = toRunStepStates({
      states: { again: 'done' },
      progress: {
        again: { done: 2, total: 3 },
        'sub/back': { done: 0, total: 5 },
        torto: { done: 'dois', total: 3 },
        ' ': { done: 1, total: 2 },
      },
    });

    expect(steps?.progress).toEqual(
      new Map([
        ['again', { done: 2, total: 3 }],
        ['sub/back', { done: 0, total: 5 }],
      ]),
    );
  });

  it('fica sem andamento na execução gravada antes do campo', () => {
    expect(toRunStepStates({ states: {} })?.progress).toEqual(new Map());
  });

  it('aceita a execução sem saída percorrida', () => {
    expect(toRunStepStates({ states: {} })?.takenExits.size).toBe(0);
  });

  it('fica sem o estado quando o campo falta ou sai do formato', () => {
    expect(toRunStepStates(undefined)).toBeNull();
    expect(toRunStepStates(null)).toBeNull();
    expect(toRunStepStates({ takenExits: [] })).toBeNull();
    expect(
      toRunStepStates({ states: { start: 'skipped' }, takenExits: [] }),
    ).toBeNull();
    expect(
      toRunStepStates({ states: { ' ': 'done' }, takenExits: [] }),
    ).toBeNull();
    expect(
      toRunStepStates({ states: { start: 'done' }, takenExits: [''] }),
    ).toBeNull();
  });
});
