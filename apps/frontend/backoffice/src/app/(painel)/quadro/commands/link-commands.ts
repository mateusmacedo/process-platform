import type { BoardCommands } from '../board-commands';
import { duplicateCardTree } from '../model/card-tree-copy';
import { convertChecklistItem } from '../model/checklist-convert';
import { addBlocker, removeBlocker } from '../model/dependencies';
import { addRelation, removeRelation } from '../model/relations';
import { attemptChange } from './attempt-change';
import { nextCardId } from './card-commands';
import type { CommandContext } from './command-context';

export type LinkCommands = Pick<
  BoardCommands,
  | 'addBlocker'
  | 'removeBlocker'
  | 'addRelation'
  | 'removeRelation'
  | 'convertChecklistItem'
  | 'duplicateCardTree'
>;

/** Comandos que ligam cards: dependência entre eles, item de checklist que vira filho e cópia do card com os filhos. */
export function linkCommands(context: CommandContext): LinkCommands {
  const { board, commit, refuse } = context;

  return {
    addBlocker: (change) =>
      Promise.resolve(
        attemptChange({
          context,
          change: (current) => addBlocker({ board: current, ...change }),
        }),
      ),
    removeBlocker: (change) =>
      commit({
        update: (current) => removeBlocker({ board: current, ...change }),
      }),
    addRelation: (change) =>
      commit({
        fresh: true,
        update: (current) => ({
          ...current,
          lanes: addRelation({ lanes: current.lanes, ...change }),
        }),
      }),
    removeRelation: (change) =>
      commit({
        fresh: true,
        update: (current) => ({
          ...current,
          lanes: removeRelation({ lanes: current.lanes, ...change }),
        }),
      }),
    convertChecklistItem: (change) => {
      const newId = nextCardId(board);
      const at = new Date().toISOString();
      const refusal = attemptChange({
        context,
        change: (current) =>
          convertChecklistItem({ board: current, ...change, newId, at }),
      });
      if (refusal !== undefined) {
        refuse(refusal);
        return Promise.resolve(undefined);
      }
      return Promise.resolve(newId);
    },
    duplicateCardTree: (cardId) => {
      const at = new Date().toISOString();
      const preview = duplicateCardTree({ board, cardId, at });
      if (!preview.ok) {
        refuse(preview.message);
        return Promise.resolve(undefined);
      }
      commit({
        update: (current) => {
          const result = duplicateCardTree({ board: current, cardId, at });
          return result.ok ? result.board : current;
        },
      });
      return Promise.resolve(preview.copyId);
    },
  };
}
