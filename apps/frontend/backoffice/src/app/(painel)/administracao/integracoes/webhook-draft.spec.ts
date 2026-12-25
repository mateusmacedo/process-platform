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
    events: ['card.created.v1'],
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
    const withMoved = withEvent(
      validDraft({ events: [] }),
      'card.moved.v1',
      true,
    );
    const withBoth = withEvent(withMoved, 'card.created.v1', true);
    expect(withBoth.events).toEqual(['card.created.v1', 'card.moved.v1']);
    const withoutCreated = withEvent(withBoth, 'card.created.v1', false);
    expect(withoutCreated.events).toEqual(['card.moved.v1']);
    expect(withEvent(withBoth, 'card.moved.v1', true).events).toEqual([
      'card.created.v1',
      'card.moved.v1',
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
      events: ['card.created.v1'],
      enabled: true,
    });
  });

  it('copia uma inscrição existente sem compartilhar a lista de eventos', () => {
    const webhook = fakeWebhook({ events: ['run.closed.v1'] });
    const draft = draftOf(webhook);
    expect(draft.events).toEqual(['run.closed.v1']);
    expect(draft.events).not.toBe(webhook.events);
  });
});
