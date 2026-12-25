import { describe, expect, it } from 'vitest';
import {
  toDelivery,
  toDeliveryPage,
  toWebhook,
  toWebhookCreated,
  toWebhookList,
} from './webhook-contract-readers';

const WEBHOOK = {
  id: 'wh-1',
  name: 'Pedidos',
  url: 'https://pedidos.exemplo.com/eventos',
  events: ['card.created.v1', 'run.closed.v1'],
  enabled: true,
  removalPending: false,
  revision: 2,
  createdAt: '2026-12-10T10:00:00.000Z',
  updatedAt: '2026-12-11T10:00:00.000Z',
};

const DELIVERY = {
  id: 'd-1',
  eventId: 'e-1',
  eventType: 'card.created.v1',
  state: 'failed',
  attempts: 2,
  lastStatusCode: null,
  lastResponseSummary: 'destino_recusado',
  nextAttemptAt: null,
  createdAt: '2026-12-16T10:00:00.000Z',
};

describe('leitura da inscrição', () => {
  it('lê uma inscrição do contrato, sem segredo', () => {
    const webhook = toWebhook(WEBHOOK);

    expect(webhook).toEqual({
      ...WEBHOOK,
      events: ['card.created.v1', 'run.closed.v1'],
    });
    expect(webhook).not.toHaveProperty('secret');
  });

  it('lê a inscrição da mensagem enviada com o nome que o serviço devolve', () => {
    const events = ['message.sent.v1'];

    expect(toWebhook({ ...WEBHOOK, events })?.events).toEqual(events);
  });

  it('recusa a inscrição com um evento que a tela não conhece', () => {
    expect(toWebhook({ ...WEBHOOK, events: ['card.apagado'] })).toBeNull();
  });

  it('recusa a inscrição sem um campo do contrato', () => {
    expect(toWebhook({ ...WEBHOOK, revision: 'dois' })).toBeNull();
    expect(toWebhook(undefined)).toBeNull();
  });

  it('lê a lista e recusa a lista com uma inscrição inválida', () => {
    expect(toWebhookList({ items: [WEBHOOK] })).toEqual([
      { ...WEBHOOK, events: ['card.created.v1', 'run.closed.v1'] },
    ]);
    expect(toWebhookList({ items: [{ ...WEBHOOK, id: '' }] })).toBeNull();
    expect(toWebhookList('lista')).toBeNull();
  });
});

describe('leitura da criação', () => {
  it('traz o segredo quando a resposta o devolve', () => {
    const created = toWebhookCreated({ ...WEBHOOK, secret: 'whsec_123' });

    expect(created?.secret).toBe('whsec_123');
    expect(created?.webhook.id).toBe('wh-1');
  });

  it('devolve segredo nulo quando a repetição não o traz', () => {
    expect(toWebhookCreated(WEBHOOK)?.secret).toBeNull();
  });

  it('recusa a resposta que não é uma inscrição', () => {
    expect(toWebhookCreated({ secret: 'whsec_123' })).toBeNull();
  });
});

describe('leitura das entregas', () => {
  it('aceita o último código HTTP e a próxima tentativa ausentes ou nulos', () => {
    const { lastStatusCode: _, ...withoutStatus } = DELIVERY;

    expect(toDelivery(DELIVERY)).toMatchObject({
      lastStatusCode: null,
      nextAttemptAt: null,
    });
    expect(toDelivery(withoutStatus)).toMatchObject({ lastStatusCode: null });
    expect(toDelivery({ ...DELIVERY, lastStatusCode: 502 })).toMatchObject({
      lastStatusCode: 502,
    });
    expect(
      toDelivery({ ...DELIVERY, nextAttemptAt: '2026-12-17T10:00:00.000Z' }),
    ).toMatchObject({
      nextAttemptAt: '2026-12-17T10:00:00.000Z',
    });
  });

  it('recusa estado desconhecido e código HTTP fora da faixa', () => {
    expect(toDelivery({ ...DELIVERY, state: 'perdida' })).toBeNull();
    expect(toDelivery({ ...DELIVERY, lastStatusCode: 42 })).toBeNull();
    expect(toDelivery(null)).toBeNull();
  });

  it('lê a página com o cursor nulo na última e com o cursor quando há mais', () => {
    expect(toDeliveryPage({ items: [DELIVERY], nextCursor: null })).toEqual({
      items: [expect.objectContaining({ id: 'd-1' })],
      nextCursor: null,
    });
    expect(toDeliveryPage({ items: [], nextCursor: 'c-2' })?.nextCursor).toBe(
      'c-2',
    );
    expect(toDeliveryPage({ items: [] })?.nextCursor).toBeNull();
    expect(toDeliveryPage({ items: [{ ...DELIVERY, state: 'x' }] })).toBeNull();
    expect(toDeliveryPage(42)).toBeNull();
  });
});
