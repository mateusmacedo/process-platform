import { toTrail } from './process-simulation-trail-readers';

const thrown = {
  type: 'error-thrown',
  step: 'fim',
  name: 'Falhou',
  errorCode: 'E1',
  errorName: 'Recusado',
  origin: 'event',
};
const caught = {
  type: 'error-caught',
  step: 'a',
  exception: 'borda',
  errorCode: null,
};
const unresolved = {
  type: 'error-unresolved',
  step: 'a',
  token: 't1',
  errorName: 'E2',
  errorCode: 'E2',
  origin: 'activity',
};
const propagated = {
  type: 'error-propagated',
  errorName: 'Recusado',
  values: { motivo: 'x' },
};

describe('trilha de erros', () => {
  it('lê os quatro acontecimentos, com o que o serviço omite', () => {
    const trail = toTrail([thrown, caught, unresolved, propagated]);

    expect(trail).toEqual([
      thrown,
      { ...caught, name: 'a', exceptionName: 'borda' },
      { ...unresolved, name: 'a' },
      { ...propagated, errorCode: null },
    ]);
  });

  it('recusa a resposta com um acontecimento fora do formato', () => {
    const broken = [
      { ...thrown, origin: 'x' },
      { ...thrown, step: '' },
      { ...caught, exception: undefined },
      { ...unresolved, token: undefined },
      { ...propagated, errorName: undefined },
    ];

    for (const effect of broken) {
      expect(toTrail([effect])).toBeNull();
    }
  });
});
