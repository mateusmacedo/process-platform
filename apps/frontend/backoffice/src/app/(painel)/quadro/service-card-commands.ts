import type { ProblemField } from '@/shared/api/problem';

import type { BoardCommands } from './board-commands';
import type { BoardCardType } from './model/board';
import type { CardFieldValue } from './model/card-field-types';
import { cardTypesOf } from './model/card-types';
import { cardOf, type ServiceCommandKit } from './service-command-kit';
import type { FieldChanges } from './store/board-intents';

/** O conteúdo do card que muda por comando próprio: dados, checklist, comentários, anexos, etiquetas, tipo e campos. */
export type ServiceCardCommands = Pick<
  BoardCommands,
  | 'setAssignee'
  | 'setDueDate'
  | 'setDueDone'
  | 'addChecklistItem'
  | 'toggleChecklistItem'
  | 'removeChecklistItem'
  | 'convertChecklistItem'
  | 'addComment'
  | 'removeComment'
  | 'addAttachment'
  | 'removeAttachment'
  | 'toggleLabel'
  | 'setCardType'
  | 'setCardFields'
>;

const NO_REFUSED_FIELDS: readonly ProblemField[] = [];

/** Os valores iniciais do tipo, que a tela mostra, gravados junto com a troca de tipo; `undefined` sem nenhum. */
export function defaultFieldsOf(
  type: BoardCardType | undefined,
): FieldChanges | undefined {
  const fields: Record<string, CardFieldValue> = {};
  let found = false;
  for (const field of type?.fields ?? []) {
    if (field.defaultValue !== undefined) {
      fields[field.name] = field.defaultValue;
      found = true;
    }
  }
  return found ? fields : undefined;
}

/** Os comandos do conteúdo do card no serviço `board`: cada um vira uma intenção, na ordem pedida. */
export function serviceCardCommands(
  kit: ServiceCommandKit,
): ServiceCardCommands {
  const { board, fire, create, sender } = kit;
  return {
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
    convertChecklistItem: ({ cardId, itemId }) =>
      create({ kind: 'convert-checklist-item', cardId, itemId }),
    addComment: ({ cardId, text }) =>
      fire({ kind: 'add-comment', cardId, text }),
    removeComment: ({ cardId, commentId, revision }) =>
      fire({ kind: 'remove-comment', cardId, commentId, revision }),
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
    setCardType: ({ cardId, typeId }) => {
      const type = cardTypesOf(board).find(
        (candidate) => candidate.id === typeId,
      );
      fire({
        kind: 'set-card-type',
        cardId,
        typeId: typeId ?? null,
        fields: defaultFieldsOf(type),
      });
    },
    setCardFields: async ({ cardId, fields }) => {
      const outcome = await sender.store.send({
        kind: 'edit-card',
        cardId,
        fields,
      });
      if (outcome.kind !== 'refused') {
        return NO_REFUSED_FIELDS;
      }
      if (outcome.fields !== undefined && outcome.fields.length > 0) {
        return outcome.fields;
      }
      sender.refuse(outcome.message);
      return NO_REFUSED_FIELDS;
    },
  };
}
