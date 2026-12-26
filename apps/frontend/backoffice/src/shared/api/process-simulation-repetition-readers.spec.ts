import { toTrail } from './process-simulation-trail-readers';

const ON_STEP = { step: 'cotar', name: 'Cotar' };

describe('toTrail: etapa que se repete', () => {
  it('lê o começo, com o modo e quantas instâncias a origem deu', () => {
    const started = {
      type: 'repetition-started',
      ...ON_STEP,
      mode: 'sequential',
      instances: 3,
    };

    expect(toTrail([started])).toEqual([started]);
  });

  it('lê o fim, com o motivo e as contagens', () => {
    const ended = {
      type: 'repetition-ended',
      ...ON_STEP,
      created: 3,
      completed: 2,
      terminated: 1,
      ending: 'completion_condition',
    };

    expect(toTrail([{ ...ended, mode: 'parallel' }])).toEqual([ended]);
  });

  it.each(['repetition-problem', 'repetition-stopped'])(
    'lê %s com a mensagem do serviço',
    (type) => {
      const effect = { type, ...ON_STEP, message: 'sem a lista' };

      expect(toTrail([effect])).toEqual([effect]);
      expect(toTrail([{ type, step: 'cotar' }])).toEqual([
        { type, step: 'cotar', name: 'cotar', message: '' },
      ]);
    },
  );

  it.each([
    ['o começo sem a contagem', { type: 'repetition-started', ...ON_STEP }],
    [
      'o começo com o modo que o painel não conhece',
      {
        type: 'repetition-started',
        ...ON_STEP,
        mode: 'outro',
        instances: 1,
      },
    ],
    ['o fim sem as contagens', { type: 'repetition-ended', ...ON_STEP }],
    ['o problema sem a etapa', { type: 'repetition-problem' }],
    ['a parada sem a etapa', { type: 'repetition-stopped' }],
  ])('recusa %s', (_name, effect) => {
    expect(toTrail([effect])).toBeNull();
  });
});
