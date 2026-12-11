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
