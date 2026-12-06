import type { BoardRuleName } from '@/shared/api/board-contract';
import type { BoardCommands, ConfigureSettings } from './board-commands';
import {
  type Board,
  type BoardCard,
  type BoardRules,
  findCard,
} from './model/board';
import { isValidKeyPrefix, normalizeKeyPrefix } from './model/config';
import { visibleLanes } from './model/lane-state';
import {
  type IntentSender,
  sendIntent,
  serviceProcessCommands,
} from './service-process-commands';
import type { BoardIntent } from './store/board-intents';
import type { BoardCommandStore } from './store/board-store';
import { moveIntentOf } from './store/lanes-move';
import { transitionRefusal } from './store/transition-intents';

export interface ServiceBoardCommandsParams {
  readonly store: Pick<BoardCommandStore, 'send' | 'snapshot'>;
  /** O quadro como está na tela agora. */
  readonly board: Board;
  /** Avisa a tela da recusa, com o motivo em uma frase. */
  readonly refuse: (text: string) => void;
  /** Mostra ou esconde a coluna de arquivados, preferência só desta tela. */
  readonly setArchiveLaneHidden: (hidden: boolean) => void;
}

const RULE_NAMES: readonly BoardRuleName[] = [
  'parentWaitsChildren',
  'parentFollowsChildren',
  'doneWaitsProcess',
  'processEndMovesCard',
  'doneWaitsBlockers',
  'childInherits',
];

interface ConfigurePart {
  /** Nome da parte, para dizer qual não foi salva. */
  readonly part: string;
  readonly intent: BoardIntent;
}

/** A configuração pedida na janela, sobre o quadro como está na tela. */
export interface ConfigureRequest {
  readonly board: Board;
  readonly settings: ConfigureSettings;
}

function prefixPart({ board, settings }: ConfigureRequest): ConfigurePart[] {
  if (settings.keyPrefix === undefined) {
    return [];
  }
  const codePrefix = normalizeKeyPrefix(settings.keyPrefix);
  if (!isValidKeyPrefix(codePrefix) || codePrefix === board.config.keyPrefix) {
    return [];
  }
  return [
    {
      part: 'o prefixo do código',
      intent: { kind: 'code-prefix', codePrefix },
    },
  ];
}

function donePart({ board, settings }: ConfigureRequest): ConfigurePart[] {
  const { doneLaneId } = settings;
  if (
    doneLaneId === undefined ||
    (doneLaneId ?? undefined) === board.config.doneLaneId
  ) {
    return [];
  }
  return [
    {
      part: 'a coluna de conclusão',
      intent: { kind: 'done-column', columnId: doneLaneId },
    },
  ];
}

function ruleParts({ board, settings }: ConfigureRequest): ConfigurePart[] {
  const { rules } = settings;
  if (rules === undefined) {
    return [];
  }
  const current: BoardRules = board.config.rules ?? {};
  const parts: ConfigurePart[] = [];
  for (const rule of RULE_NAMES) {
    const enabled = rules[rule] === true;
    if (enabled !== (current[rule] === true)) {
      parts.push({
        part: 'uma regra do quadro',
        intent: { kind: 'rule', rule, enabled },
      });
    }
  }
  return parts;
}

function bindingsPart({ board, settings }: ConfigureRequest): ConfigurePart[] {
  const { startBindings } = settings;
  if (
    startBindings === undefined ||
    startBindings === board.config.startBindings
  ) {
    return [];
  }
  return [
    {
      part: 'os inícios automáticos de processo',
      intent: {
        kind: 'legacy-bindings',
        startBindings,
        processes: board.processes ?? [],
      },
    },
  ];
}

/** Um comando por parte da configuração que mudou, na ordem da janela. */
export function configureParts(request: ConfigureRequest): ConfigurePart[] {
  return [
    ...prefixPart(request),
    ...donePart(request),
    ...ruleParts(request),
    ...bindingsPart(request),
  ];
}

interface CardLookup {
  readonly board: Board;
  readonly cardId: string;
}

function cardOf({ board, cardId }: CardLookup): BoardCard | undefined {
  return findCard({ lanes: board.lanes, cardId })?.card;
}

/**
 * Os comandos da tela sobre o quadro que vive no serviço `board`: cada pedido vira uma intenção, enviada na ordem em
 * que foi feita. O que cria espera o id do serviço; a recusa chega pelo aviso do quadro.
 */
export function serviceBoardCommands(
  params: ServiceBoardCommandsParams,
): BoardCommands {
  const { store, board, refuse } = params;
  const sender: IntentSender = { store, refuse };

  function fire(intent: BoardIntent) {
    void sendIntent(sender, intent);
  }

  async function create(intent: BoardIntent): Promise<string | undefined> {
    const outcome = await sendIntent(sender, intent);
    return outcome.kind === 'done' ? outcome.createdId : undefined;
  }

  const process = serviceProcessCommands({ sender, board });

  return {
    ...process.commands,
    configure: (settings) => {
      for (const { part, intent } of configureParts({ board, settings })) {
        void store.send(intent).then((outcome) => {
          if (outcome.kind === 'refused') {
            refuse(`Não foi possível salvar ${part}: ${outcome.message}`);
          }
        });
      }
    },
    setLanes: (change) => {
      const after = { ...board, lanes: change.lanes };
      const refusal = transitionRefusal({ before: board, after });
      if (refusal !== undefined) {
        refuse(refusal);
        return false;
      }
      const intent = moveIntentOf({ before: board.lanes, after: change.lanes });
      if (intent !== null) {
        fire(intent);
        process.react({ before: board, after });
      }
      return true;
    },
    addLane: (title) => {
      const name = title.trim();
      if (!name) {
        return Promise.resolve(undefined);
      }
      return create({ kind: 'add-column', name });
    },
    renameLane: ({ laneId, title }) =>
      fire({ kind: 'rename-column', columnId: laneId, name: title }),
    removeLane: ({ laneId, moveCardsTo }) => {
      const lane = board.lanes.find((candidate) => candidate.id === laneId);
      if (moveCardsTo !== undefined) {
        for (const card of lane?.cards ?? []) {
          fire({ kind: 'move-card', cardId: card.id, columnId: moveCardsTo });
        }
      }
      fire({ kind: 'remove-column', columnId: laneId });
    },
    setWipLimit: ({ laneId, limit, strict }) =>
      fire({
        kind: 'wip-limit',
        columnId: laneId,
        limit: limit ?? null,
        strict: strict === true,
      }),
    setLaneHidden: ({ laneId, hidden }) => {
      const shown = visibleLanes(board.lanes);
      const lastShown = shown.length === 1 && shown[0]?.id === laneId;
      if (hidden && lastShown) {
        return;
      }
      fire({ kind: 'show-column', columnId: laneId, hidden });
    },
    showAllLanes: () => {
      for (const lane of board.lanes) {
        if (lane.hidden) {
          fire({ kind: 'show-column', columnId: lane.id, hidden: false });
        }
      }
    },
    setLaneLocked: ({ laneId, locked }) =>
      fire({ kind: 'lock-column', columnId: laneId, locked }),
    setArchiveLaneHidden: params.setArchiveLaneHidden,

    addCard: async ({ laneId, title, parentId }) => {
      if (!title.trim()) {
        return undefined;
      }
      const createdId = await create({
        kind: 'add-card',
        columnId: laneId,
        title,
        parentId,
      });
      const latest = store.snapshot().board;
      if (createdId !== undefined && latest !== null) {
        process.react({ before: board, after: latest });
      }
      return createdId;
    },
    updateCard: ({ cardId, patch }) =>
      fire({
        kind: 'edit-card',
        cardId,
        title: patch.title,
        description: patch.description,
      }),
    moveCardToLane: ({ cardId, laneId }) => {
      fire({ kind: 'move-card', cardId, columnId: laneId });
    },
    setParent: ({ cardId, parentId }) =>
      fire({ kind: 'parent', cardId, parentId: parentId ?? null }),
    duplicateCard: (cardId) => create({ kind: 'copy-card', cardId }),

    setAssignee: ({ cardId, assigneeId }) =>
      fire({ kind: 'assignee', cardId, personId: assigneeId ?? null }),
    setDueDate: ({ cardId, dueDate }) =>
      fire({ kind: 'due', cardId, date: dueDate ?? null }),
    setDueDone: ({ cardId, done }) => fire({ kind: 'due-done', cardId, done }),
    addChecklistItem: ({ cardId, text }) =>
      fire({ kind: 'add-checklist-item', cardId, text }),
    toggleChecklistItem: ({ cardId, itemId }) => {
      const item = cardOf({ board, cardId })?.checklist?.find(
        (entry) => entry.id === itemId,
      );
      fire({ kind: 'check-item', cardId, itemId, done: item?.done !== true });
    },
    removeChecklistItem: ({ cardId, itemId }) =>
      fire({ kind: 'remove-checklist-item', cardId, itemId }),
    addComment: ({ cardId, text }) =>
      fire({ kind: 'add-comment', cardId, text }),
    removeComment: ({ cardId, commentId }) =>
      fire({ kind: 'remove-comment', cardId, commentId }),
    addAttachment: ({ cardId, attachment }) =>
      fire({
        kind: 'add-attachment',
        cardId,
        name: attachment.name,
        url: attachment.url,
      }),
    removeAttachment: ({ cardId, attachmentId }) =>
      fire({ kind: 'remove-attachment', cardId, attachmentId }),

    toggleLabel: ({ cardId, labelId }) => {
      const on =
        cardOf({ board, cardId })?.labelIds?.includes(labelId) !== true;
      fire({ kind: 'card-label', cardId, labelId, on });
    },
    createLabel: async ({ name, color, cardId }) => {
      if (!name.trim()) {
        return undefined;
      }
      const labelId = await create({ kind: 'add-label', name, color });
      if (labelId !== undefined && cardId !== undefined) {
        fire({ kind: 'card-label', cardId, labelId, on: true });
      }
      return labelId;
    },
    updateLabel: ({ labelId, patch }) =>
      fire({
        kind: 'edit-label',
        labelId,
        name: patch.name,
        color: patch.color,
      }),
    removeLabel: (labelId) => fire({ kind: 'remove-label', labelId }),

    setCardType: ({ cardId, typeId }) =>
      fire({ kind: 'set-card-type', cardId, typeId: typeId ?? null }),
    createCardType: ({ name, color }) => {
      if (!name.trim()) {
        return Promise.resolve(undefined);
      }
      return create({ kind: 'add-card-type', name, color });
    },
    updateCardType: ({ typeId, patch }) =>
      fire({
        kind: 'edit-card-type',
        typeId,
        name: patch.name,
        color: patch.color,
      }),
    removeCardType: (typeId) => fire({ kind: 'remove-card-type', typeId }),

    archiveCard: (cardId) => fire({ kind: 'archive-card', cardId }),
    restoreArchived: (entryId) =>
      fire({ kind: 'restore-card', cardId: entryId }),

    addBlocker: async ({ cardId, blockerId }) => {
      const outcome = await store.send({
        kind: 'blocker',
        cardId,
        blockerId,
        on: true,
      });
      return outcome.kind === 'refused' ? outcome.message : undefined;
    },
    removeBlocker: ({ cardId, blockerId }) =>
      fire({ kind: 'blocker', cardId, blockerId, on: false }),
    addRelation: ({ cardId, relation }) =>
      fire({
        kind: 'relation',
        cardId,
        relatedCardId: relation.cardId,
        on: true,
      }),
    removeRelation: ({ cardId, target }) =>
      fire({
        kind: 'relation',
        cardId,
        relatedCardId: target.cardId,
        on: false,
      }),
    convertChecklistItem: ({ cardId, itemId }) =>
      create({ kind: 'convert-checklist-item', cardId, itemId }),
    duplicateCardTree: (cardId) => create({ kind: 'copy-card', cardId }),
  };
}
