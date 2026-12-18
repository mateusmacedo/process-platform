import { describe, expect, it } from 'vitest';
import { fakeWebhook } from './integrations-test-kit';
import {
  draftOf,
  draftProblems,
  emptyDraft,
  fieldsOf,
  type WebhookDraft,
  withEvent,
} from './webhook-draft';

function validDraft(overrides: Partial<WebhookDraft> = {}): WebhookDraft {
  return {
    name: 'Pedidos',
    url: 'https://pedidos.exemplo.com/eventos',
    events: ['card.created'],
    enabled: true,
    ...overrides,
  };
}

describe('rascunho do webhook', () => {
  it('nasce ligado, sem nome, sem URL e sem evento', () => {
    expect(emptyDraft()).toEqual({
      name: '',
      url: '',
      events: [],
      enabled: true,
    });
  });

  it('aceita uma URL https e uma http, e recusa o que não é URL web', () => {
    expect(draftProblems(validDraft())).toEqual({});
    expect(
      draftProblems(validDraft({ url: 'http://interno.exemplo.com/x' })).url,
    ).toBeUndefined();
    expect(
      draftProblems(validDraft({ url: 'ftp://arquivo.exemplo.com' })).url,
    ).toBeDefined();
    expect(
      draftProblems(validDraft({ url: 'pedidos sem protocolo' })).url,
    ).toBeDefined();
  });

  it('exige nome não vazio, mesmo com espaços, e ao menos um evento', () => {
    const problems = draftProblems(validDraft({ name: '   ', events: [] }));
    expect(problems.name).toBe('Informe o nome do webhook.');
    expect(problems.events).toBe('Escolha ao menos um evento.');
  });

  it('liga e desliga um evento sem repetir, na ordem do catálogo', () => {
    const withMoved = withEvent(validDraft({ events: [] }), 'card.moved', true);
    const withBoth = withEvent(withMoved, 'card.created', true);
    expect(withBoth.events).toEqual(['card.created', 'card.moved']);
    const withoutCreated = withEvent(withBoth, 'card.created', false);
    expect(withoutCreated.events).toEqual(['card.moved']);
    expect(withEvent(withBoth, 'card.moved', true).events).toEqual([
      'card.created',
      'card.moved',
    ]);
  });

  it('leva nome e URL sem espaços nas pontas para o pedido', () => {
    expect(
      fieldsOf(
        validDraft({ name: '  Pedidos  ', url: ' https://a.exemplo.com ' }),
      ),
    ).toEqual({
      name: 'Pedidos',
      url: 'https://a.exemplo.com',
      events: ['card.created'],
      enabled: true,
    });
  });

  it('copia uma inscrição existente sem compartilhar a lista de eventos', () => {
    const webhook = fakeWebhook({ events: ['run.closed'] });
    const draft = draftOf(webhook);
    expect(draft.events).toEqual(['run.closed']);
    expect(draft.events).not.toBe(webhook.events);
  });
});
