import type { EventTrailEffect } from '@/shared/api/process-simulation-event-contract';

import { SUBSCRIBED_DECLARATIONS } from './model/declarations-test-kit';
import { escalationLabel, eventLineOf } from './simulation-event-text';

const textOf = (effect: EventTrailEffect) =>
  eventLineOf({ effect, declarations: SUBSCRIBED_DECLARATIONS }).text;

const ON_STEP = { step: 'a', name: 'Cobrar' };
const CAUGHT = {
  ...ON_STEP,
  exception: 'b',
  exceptionName: 'Borda',
  interrupting: false,
};
const ESCALATION = { escalationName: 'Atraso', escalationCode: 'AT' };

const LINES: readonly (readonly [EventTrailEffect, string])[] = [
  [
    { ...ON_STEP, ...ESCALATION, type: 'escalation-thrown', origin: 'event' },
    'Cobrar: escalação Atraso (AT) lançada pelo evento de lançamento.',
  ],
  [
    { ...CAUGHT, type: 'escalation-caught', escalationCode: 'AT' },
    'Cobrar: escalação AT capturada, sem interromper a atividade, pela borda Borda.',
  ],
  [
    {
      ...CAUGHT,
      type: 'escalation-caught',
      escalationCode: null,
      interrupting: true,
    },
    'Cobrar: escalação capturada, pela borda Borda.',
  ],
  [
    {
      ...ON_STEP,
      ...ESCALATION,
      type: 'escalation-unresolved',
      origin: 'child',
    },
    'Cobrar: escalação Atraso (AT) sem captura; o caminho segue.',
  ],
  [
    { ...ESCALATION, type: 'escalation-propagated', values: {} },
    'Escalação Atraso (AT) sem captura: sobe para o processo que chamou.',
  ],
  [
    { ...ON_STEP, type: 'signal-thrown', signalName: 'pago', values: {} },
    'Cobrar: sinal pago lançado.',
  ],
  [
    { ...CAUGHT, type: 'signal-caught', signalName: 'pago' },
    'Cobrar: sinal pago capturado, sem interromper a atividade, pela borda Borda.',
  ],
  [
    { type: 'subscription-opened', step: 'a', token: 't', signalName: 'pago' },
    'Uma etapa passa a escutar o sinal pago.',
  ],
  [
    { type: 'subscription-closed', step: 'a', token: 't', signalName: null },
    'Uma etapa deixa de escutar qualquer sinal.',
  ],
];

const MESSAGE = { messageName: 'pedido' };

const MESSAGE_LINES: readonly (readonly [EventTrailEffect, string])[] = [
  [
    { ...ON_STEP, ...MESSAGE, type: 'message-sent', values: {} },
    'Cobrar: mensagem pedido enviada.',
  ],
  [
    { ...CAUGHT, ...MESSAGE, type: 'message-caught', cancelledActivities: [] },
    'Cobrar: mensagem pedido capturada, sem interromper a atividade, pela borda Borda.',
  ],
  [
    {
      ...CAUGHT,
      ...MESSAGE,
      type: 'message-caught',
      interrupting: true,
      cancelledActivities: ['t'],
    },
    'Cobrar: mensagem pedido capturada, pela borda Borda. A atividade em curso foi cancelada, e o efeito dela pode ter ocorrido.',
  ],
  [
    {
      ...ON_STEP,
      ...MESSAGE,
      type: 'message-mismatched',
      fields: ['cliente.idade', 'itens[2]'],
    },
    'Cobrar: a mensagem pedido trouxe campos que não servem à estrutura dela: cliente.idade, itens[2]. Eles ficam de fora.',
  ],
  [
    {
      ...MESSAGE,
      type: 'message-wait-opened',
      step: 'a',
      token: 't',
      exception: null,
    },
    'Uma etapa passa a esperar a mensagem pedido.',
  ],
  [
    {
      ...MESSAGE,
      type: 'message-wait-closed',
      step: 'a',
      token: 't',
      exception: 'b',
    },
    'Uma etapa deixa de esperar a mensagem pedido.',
  ],
  [
    {
      ...ON_STEP,
      ...MESSAGE,
      type: 'correlation-updated',
      key: 'k-1',
      keyName: 'Pedido',
      origin: 'sent',
    },
    'Cobrar: a mensagem pedido enviada preencheu a chave de correlação Pedido.',
  ],
  [
    {
      ...ON_STEP,
      ...MESSAGE,
      type: 'correlation-updated',
      key: 'k-1',
      keyName: 'Pedido',
      origin: 'received',
    },
    'Cobrar: a mensagem pedido recebida preencheu a chave de correlação Pedido.',
  ],
];

const CALCULATED = {
  type: 'correlation-updated',
  key: 'k-pedido',
  keyName: 'Pedido',
  origin: 'context',
} as const;

const CALCULATED_LINES: readonly (readonly [EventTrailEffect, string])[] = [
  [
    CALCULATED,
    'Os dados do processo mudaram a chave de correlação Pedido (Valor do pedido).',
  ],
  [
    { ...CALCULATED, key: 'k-sumiu' },
    'Os dados do processo mudaram a chave de correlação Pedido.',
  ],
  [
    { ...CALCULATED, calledBy: ON_STEP },
    'Cobrar: os dados do processo chamado mudaram a chave de correlação Pedido.',
  ],
];

describe('eventLineOf', () => {
  it.each(MESSAGE_LINES)('diz a mensagem em texto %o', (effect, text) => {
    expect(textOf(effect)).toBe(text);
  });

  it.each(CALCULATED_LINES)(
    'diz a chave que os dados mudaram %o',
    (effect, text) => {
      expect(textOf(effect)).toBe(text);
    },
  );

  it.each(LINES)('diz em texto %o', (effect, text) => {
    expect(textOf(effect)).toBe(text);
  });

  it('não repete o código igual ao nome nem o código ausente', () => {
    expect(
      escalationLabel({ escalationName: 'AT', escalationCode: 'AT' }),
    ).toBe('AT');
    expect(
      escalationLabel({ escalationName: 'Atraso', escalationCode: null }),
    ).toBe('Atraso');
  });
});
