import { toTrail } from './process-simulation-trail-readers';

const ON_STEP = { step: 'a', name: 'Cobrar' };
const CAUGHT = { ...ON_STEP, exception: 'b' };

describe('leitura das mensagens da trilha', () => {
  const messageName = 'pedido';

  it('lê cada efeito, com o que o serviço omite preenchido', () => {
    const wait = { step: 'a', token: 't', messageName };
    const trail = toTrail([
      { ...ON_STEP, type: 'message-sent', messageName },
      {
        ...CAUGHT,
        type: 'message-caught',
        messageName,
        interrupting: true,
        cancelledActivities: ['t', 1],
      },
      { ...CAUGHT, type: 'message-caught', messageName },
      {
        ...ON_STEP,
        type: 'message-mismatched',
        messageName,
        fields: ['valor'],
      },
      { ...wait, type: 'message-wait-opened', exception: 'b' },
      { ...wait, type: 'message-wait-closed', exception: null },
    ]);

    expect(trail).toEqual([
      { ...ON_STEP, type: 'message-sent', messageName, values: {} },
      {
        ...CAUGHT,
        type: 'message-caught',
        messageName,
        exceptionName: 'b',
        interrupting: true,
        cancelledActivities: ['t'],
      },
      {
        ...CAUGHT,
        type: 'message-caught',
        messageName,
        exceptionName: 'b',
        interrupting: false,
        cancelledActivities: [],
      },
      {
        ...ON_STEP,
        type: 'message-mismatched',
        messageName,
        fields: ['valor'],
      },
      { ...wait, type: 'message-wait-opened', exception: 'b' },
      { ...wait, type: 'message-wait-closed', exception: null },
    ]);
  });

  it.each([
    'message-sent',
    'message-caught',
    'message-mismatched',
    'message-wait-opened',
    'message-wait-closed',
  ])('recusa a resposta com %s incompleto', (type) => {
    expect(toTrail([{ type }])).toBeNull();
  });
});

describe('leitura das chaves de correlação da trilha', () => {
  const type = 'correlation-updated';
  const filled = {
    ...ON_STEP,
    type,
    messageName: 'pedido',
    key: 'k-1',
    origin: 'sent',
  };

  it('lê a chave preenchida, com o id no lugar do nome que falta', () => {
    const trail = toTrail([
      { ...filled, keyName: 'Pedido' },
      { ...filled, origin: 'received' },
    ]);

    expect(trail).toEqual([
      { ...filled, keyName: 'Pedido' },
      { ...filled, keyName: 'k-1', origin: 'received' },
    ]);
  });

  it('lê a chave que os dados mudaram, sem etapa e sem mensagem', () => {
    const calculated = { type, key: 'k-1', origin: 'context' };
    const nothing = { step: null, name: null, messageName: null };

    expect(
      toTrail([
        { ...calculated, ...nothing, keyName: 'Pedido' },
        calculated,
        { ...calculated, ...ON_STEP, messageName: null, keyName: 'Pedido' },
      ]),
    ).toEqual([
      { ...calculated, keyName: 'Pedido' },
      { ...calculated, keyName: 'k-1' },
      { ...calculated, keyName: 'Pedido', calledBy: ON_STEP },
    ]);
  });

  it('recusa a chave que os dados mudaram sem o id dela', () => {
    expect(
      toTrail([{ type, origin: 'context', keyName: 'Pedido' }]),
    ).toBeNull();
  });

  it.each(['step', 'messageName', 'key', 'origin'])(
    'recusa a resposta com a chave preenchida sem %s',
    (member) => {
      expect(toTrail([{ ...filled, [member]: undefined }])).toBeNull();
    },
  );

  it.each(['correlation-mismatched', 'correlation-not-evaluated'])(
    'deixa %s de fora: o problema da etapa que vem junto já diz o motivo',
    (skipped) => {
      const problem = {
        ...ON_STEP,
        type: 'node-problem',
        code: 'correlation-mismatch',
        message: 'A mensagem pedido leva outro valor em: Pedido.',
      };

      expect(toTrail([{ ...ON_STEP, type: skipped }, problem])).toEqual([
        problem,
      ]);
    },
  );
});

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
