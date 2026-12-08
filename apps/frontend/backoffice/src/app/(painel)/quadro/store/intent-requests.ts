import type { BoardIntent } from './board-intents';
import {
  type CardExtraRequest,
  sendCardExtraIntent,
} from './card-extra-requests';
import { sendCardChangeIntent } from './card-intent-requests';
import {
  type CatalogIntentKind,
  sendCatalogIntent,
} from './catalog-intent-requests';
import {
  acceptCard,
  type IntentRequest,
  type Outcome,
  parentOnScreen,
} from './intent-acceptance';
import { type LayoutIntent, sendLayoutIntent } from './layout-intent-requests';
import { cardRevisionKey } from './revision-book';

export interface SendIntentParams extends IntentRequest<BoardIntent> {}

type CoreCardIntent = Extract<
  BoardIntent,
  { readonly kind: 'add-card' | 'edit-card' | 'move-card' }
>;

const CORE_CARD_KINDS: ReadonlySet<string> = new Set([
  'add-card',
  'edit-card',
  'move-card',
]);

const LAYOUT_KINDS: ReadonlySet<string> = new Set([
  'add-column',
  'rename-column',
  'remove-column',
  'move-column',
  'show-column',
  'lock-column',
  'wip-limit',
  'done-column',
  'rule',
  'code-prefix',
]);

const CATALOG_KINDS: ReadonlySet<string> = new Set<CatalogIntentKind>([
  'add-card-type',
  'edit-card-type',
  'card-type-fields',
  'remove-card-type',
  'add-label',
  'edit-label',
  'remove-label',
  'legacy-bindings',
]);

const EXTRA_KINDS: ReadonlySet<string> = new Set<CardExtraRequest['kind']>([
  'add-comment',
  'remove-comment',
  'add-attachment',
  'remove-attachment',
  'card-process',
  'card-step-of',
]);

function isCoreCardIntent(intent: BoardIntent): intent is CoreCardIntent {
  return CORE_CARD_KINDS.has(intent.kind);
}

function isLayoutIntent(intent: BoardIntent): intent is LayoutIntent {
  return LAYOUT_KINDS.has(intent.kind);
}

type CatalogBoardIntent = Extract<
  BoardIntent,
  { readonly kind: CatalogIntentKind }
>;

function isCatalogIntent(intent: BoardIntent): intent is CatalogBoardIntent {
  return CATALOG_KINDS.has(intent.kind);
}

function isExtraIntent(intent: BoardIntent): intent is CardExtraRequest {
  return EXTRA_KINDS.has(intent.kind);
}

function sendCoreCardIntent(params: IntentRequest<CoreCardIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  switch (intent.kind) {
    case 'add-card':
      return acceptCard({
        scope,
        sent: api.cards.createCard({
          workspaceId,
          boardId,
          columnId: intent.columnId,
          title: intent.title,
          parentId: intent.parentId,
          idempotencyKey,
        }),
        placement: { kind: 'end' },
        created: true,
        followUp: () => ({ cards: [intent.parentId] }),
      });
    case 'edit-card':
      return acceptCard({
        scope,
        sent: api.cards.editCard({
          workspaceId,
          cardId: intent.cardId,
          title: intent.title,
          description: intent.description,
          fields: intent.fields,
          revision: revisions.of(cardRevisionKey(intent.cardId)),
          idempotencyKey,
        }),
      });
    case 'move-card':
      return acceptCard({
        scope,
        sent: api.cards.moveCard({
          workspaceId,
          cardId: intent.cardId,
          columnId: intent.columnId,
          beforeCardId: intent.beforeCardId,
          idempotencyKey,
        }),
        placement:
          intent.beforeCardId === undefined
            ? { kind: 'end' }
            : { kind: 'before', cardId: intent.beforeCardId },
        followUp: ({ before }) => ({
          cards: [parentOnScreen({ board: before, cardId: intent.cardId })],
        }),
      });
  }
}

/** Envia a intenção como o comando dela e diz como o quadro fica com a resposta e o que reler depois. */
export function sendIntent(params: SendIntentParams): Outcome {
  const { scope, intent, idempotencyKey } = params;
  if (isCoreCardIntent(intent)) {
    return sendCoreCardIntent({ scope, intent, idempotencyKey });
  }
  if (isLayoutIntent(intent)) {
    return sendLayoutIntent({ scope, intent, idempotencyKey });
  }
  if (isCatalogIntent(intent)) {
    return sendCatalogIntent({ scope, intent, idempotencyKey });
  }
  if (isExtraIntent(intent)) {
    return sendCardExtraIntent({ scope, intent, idempotencyKey });
  }
  return sendCardChangeIntent({ scope, intent, idempotencyKey });
}
