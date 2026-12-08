import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { CardTypeData } from '@/shared/api/board-contract';
import type { RevisedLabelData } from '@/shared/api/card-extras-contract';

import type { CatalogIntent } from './board-intents';
import { schemaOfFields } from './card-type-fields';
import {
  acceptRemoval,
  acceptSummary,
  type BoardScope,
  type IntentRequest,
  type Outcome,
} from './intent-acceptance';
import { boardRevisionKey, cardTypeRevisionKey } from './revision-book';
import {
  legacyBindingsValue,
  withCardType,
  withLabel,
  withoutCardType,
  withoutLabel,
} from './service-catalog';

export type CatalogIntentKind = CatalogIntent['kind'];

interface Acceptance<T> {
  readonly scope: BoardScope;
  readonly sent: Promise<ApiResult<T>>;
  /** A intenção criou o item que voltou. */
  readonly created?: boolean;
}

async function acceptCardType(params: Acceptance<CardTypeData>): Outcome {
  const { scope, sent, created = false } = params;
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  const type = result.value;
  scope.revisions.note({
    key: cardTypeRevisionKey(type.id),
    revision: type.revision,
  });
  return succeeded({
    apply: (board) => withCardType({ board, type }),
    createdId: created ? type.id : undefined,
  });
}

async function acceptLabel(params: Acceptance<RevisedLabelData>): Outcome {
  const { scope, sent, created = false } = params;
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  const label = result.value;
  scope.revisions.note({
    key: boardRevisionKey(scope.boardId),
    revision: label.revision,
  });
  return succeeded({
    apply: (board) => withLabel({ board, label }),
    createdId: created ? label.id : undefined,
  });
}

interface LabelRemovalAcceptance extends Acceptance<number | null> {
  readonly labelId: string;
}

async function acceptLabelRemoval(params: LabelRemovalAcceptance): Outcome {
  const { scope, sent, labelId } = params;
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  if (result.value !== null) {
    scope.revisions.note({
      key: boardRevisionKey(scope.boardId),
      revision: result.value,
    });
  }
  return succeeded({ apply: (board) => withoutLabel({ board, labelId }) });
}

type CardTypeIntent = Extract<
  CatalogIntent,
  {
    readonly kind:
      | 'add-card-type'
      | 'edit-card-type'
      | 'card-type-fields'
      | 'remove-card-type';
  }
>;

type LabelIntent = Extract<
  CatalogIntent,
  { readonly kind: 'add-label' | 'edit-label' | 'remove-label' }
>;

function sendCardTypeIntent(params: IntentRequest<CardTypeIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  const onBoard = { workspaceId, boardId, idempotencyKey };
  switch (intent.kind) {
    case 'add-card-type':
      return acceptCardType({
        scope,
        sent: api.board.addCardType({
          ...onBoard,
          name: intent.name,
          color: intent.color,
          fields: intent.fields ? schemaOfFields(intent.fields) : undefined,
        }),
        created: true,
      });
    case 'edit-card-type':
      return acceptCardType({
        scope,
        sent: api.board.changeCardType({
          ...onBoard,
          typeId: intent.typeId,
          name: intent.name,
          color: intent.color,
          revision: revisions.of(cardTypeRevisionKey(intent.typeId)),
        }),
      });
    case 'card-type-fields':
      return acceptCardType({
        scope,
        sent: api.board.defineCardTypeFields({
          ...onBoard,
          typeId: intent.typeId,
          fields: schemaOfFields(intent.fields),
        }),
      });
    case 'remove-card-type':
      return acceptRemoval({
        sent: api.board.removeCardType({
          ...onBoard,
          typeId: intent.typeId,
          revision: revisions.of(cardTypeRevisionKey(intent.typeId)),
        }),
        apply: (board) => withoutCardType({ board, typeId: intent.typeId }),
      });
  }
}

function sendLabelIntent(params: IntentRequest<LabelIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  const onBoard = { workspaceId, boardId, idempotencyKey };
  switch (intent.kind) {
    case 'add-label':
      return acceptLabel({
        scope,
        sent: api.board.addLabel({
          ...onBoard,
          name: intent.name,
          color: intent.color,
        }),
        created: true,
      });
    case 'edit-label':
      return acceptLabel({
        scope,
        sent: api.board.changeLabel({
          ...onBoard,
          labelId: intent.labelId,
          name: intent.name,
          color: intent.color,
          revision: revisions.of(boardRevisionKey(boardId)),
        }),
      });
    case 'remove-label':
      return acceptLabelRemoval({
        scope,
        sent: api.board.removeLabel({
          ...onBoard,
          labelId: intent.labelId,
          revision: revisions.of(boardRevisionKey(boardId)),
        }),
        labelId: intent.labelId,
      });
  }
}

const CARD_TYPE_KINDS: ReadonlySet<string> = new Set<CardTypeIntent['kind']>([
  'add-card-type',
  'edit-card-type',
  'card-type-fields',
  'remove-card-type',
]);

const LABEL_KINDS: ReadonlySet<string> = new Set<LabelIntent['kind']>([
  'add-label',
  'edit-label',
  'remove-label',
]);

function isCardTypeIntent(intent: CatalogIntent): intent is CardTypeIntent {
  return CARD_TYPE_KINDS.has(intent.kind);
}

function isLabelIntent(intent: CatalogIntent): intent is LabelIntent {
  return LABEL_KINDS.has(intent.kind);
}

/**
 * Envia a intenção sobre os catálogos do quadro ou os vínculos de processo dele. Mudar e remover um tipo levam a
 * revisão do tipo; mudar e remover uma etiqueta, a do quadro, que o catálogo de etiquetas muda.
 */
export function sendCatalogIntent(
  params: IntentRequest<CatalogIntent>,
): Outcome {
  const { scope, intent, idempotencyKey } = params;
  if (isCardTypeIntent(intent)) {
    return sendCardTypeIntent({ scope, intent, idempotencyKey });
  }
  if (isLabelIntent(intent)) {
    return sendLabelIntent({ scope, intent, idempotencyKey });
  }
  const { api, workspaceId, boardId } = scope;
  return acceptSummary({
    scope,
    sent: api.board.storeLegacyBindings({
      workspaceId,
      boardId,
      idempotencyKey,
      value: legacyBindingsValue(intent),
    }),
  });
}
