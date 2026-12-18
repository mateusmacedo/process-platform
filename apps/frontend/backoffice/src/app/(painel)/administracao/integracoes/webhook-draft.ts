import type { WebhookFields } from '@/shared/api/webhook-api';
import {
  WEBHOOK_EVENTS,
  type WebhookData,
  type WebhookEventType,
} from '@/shared/api/webhook-contract';

/** O que o formulário edita: os campos de uma inscrição, ainda sem envio. */
export interface WebhookDraft {
  readonly name: string;
  readonly url: string;
  readonly events: readonly WebhookEventType[];
  readonly enabled: boolean;
}

export type DraftField = 'name' | 'url' | 'events';

/** A recusa do próprio formulário, por campo; só aparece depois da primeira tentativa de salvar. */
export type DraftProblems = Partial<Readonly<Record<DraftField, string>>>;

const WEB_PROTOCOLS: ReadonlySet<string> = new Set(['https:', 'http:']);

export function emptyDraft(): WebhookDraft {
  return { name: '', url: '', events: [], enabled: true };
}

export function draftOf(webhook: WebhookData): WebhookDraft {
  return {
    name: webhook.name,
    url: webhook.url,
    events: [...webhook.events],
    enabled: webhook.enabled,
  };
}

/** Liga ou desliga um evento; a ordem dos eventos segue a do catálogo, para a lista ficar estável. */
export function withEvent(
  draft: WebhookDraft,
  event: WebhookEventType,
  checked: boolean,
): WebhookDraft {
  const others = draft.events.filter((current) => current !== event);
  const events = checked ? [...others, event] : others;
  return { ...draft, events: sortByCatalog(events) };
}

function sortByCatalog(
  events: readonly WebhookEventType[],
): WebhookEventType[] {
  return WEBHOOK_EVENTS.filter((event) => events.includes(event));
}

function isWebUrl(text: string): boolean {
  try {
    return WEB_PROTOCOLS.has(new URL(text).protocol);
  } catch {
    return false;
  }
}

/**
 * O que o painel recusa antes de enviar: nome vazio, URL que não é uma URL web e nenhum evento. A API recusa o resto
 * (o destino que ela não permite, por exemplo) e a tela mostra essa recusa no lugar do campo.
 */
export function draftProblems(draft: WebhookDraft): DraftProblems {
  const problems: Partial<Record<DraftField, string>> = {};
  if (draft.name.trim() === '') {
    problems.name = 'Informe o nome do webhook.';
  }
  if (!isWebUrl(draft.url.trim())) {
    problems.url = 'Informe uma URL completa, começando com https://.';
  }
  if (draft.events.length === 0) {
    problems.events = 'Escolha ao menos um evento.';
  }
  return problems;
}

/** Os campos como o pedido os leva: nome sem espaços nas pontas e URL sem espaços. */
export function fieldsOf(draft: WebhookDraft): WebhookFields {
  return {
    name: draft.name.trim(),
    url: draft.url.trim(),
    events: [...draft.events],
    enabled: draft.enabled,
  };
}
