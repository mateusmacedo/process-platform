import { toTrail } from './process-simulation-trail-readers';

const ON_STEP = { step: 'a', name: 'Cobrar' };
const CAUGHT = { ...ON_STEP, exception: 'b' };

describe('leitura das escalações e dos sinais da trilha', () => {
  it('lê cada efeito, com o que o serviço omite preenchido', () => {
    const trail = toTrail([
      {
        ...ON_STEP,
        type: 'escalation-thrown',
        escalationName: 'Atraso',
        origin: 'event',
      },
      { ...CAUGHT, type: 'escalation-caught', interrupting: true },
      {
        ...ON_STEP,
        type: 'escalation-unresolved',
        escalationName: 'Atraso',
        escalationCode: 'AT',
        origin: 'child',
      },
      { type: 'escalation-propagated', escalationName: 'Atraso' },
      { ...ON_STEP, type: 'signal-thrown', signalName: 'pago' },
      { ...CAUGHT, type: 'signal-caught', signalName: 'pago' },
      { type: 'subscription-opened', step: 'a', token: 't' },
    ]);

    expect(trail).toMatchObject([
      { type: 'escalation-thrown', escalationCode: null },
      { exceptionName: 'b', interrupting: true },
      { type: 'escalation-unresolved', escalationCode: 'AT' },
      { type: 'escalation-propagated', values: {} },
      { type: 'signal-thrown', values: {} },
      { type: 'signal-caught', interrupting: false },
      { type: 'subscription-opened', signalName: null },
    ]);
  });

  it.each([
    'escalation-thrown',
    'escalation-caught',
    'escalation-unresolved',
    'escalation-propagated',
    'signal-thrown',
    'signal-caught',
    'subscription-closed',
  ])('recusa a resposta com %s incompleto', (type) => {
    expect(toTrail([{ type }])).toBeNull();
  });
});
