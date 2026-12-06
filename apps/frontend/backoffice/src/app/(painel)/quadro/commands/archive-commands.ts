import type { BoardCommands } from '../board-commands';
import { archiveCard, restoreArchived } from '../model/archive';
import type { CommandContext } from './command-context';

export type ArchiveCommands = Pick<
  BoardCommands,
  'archiveCard' | 'restoreArchived'
>;

/** Comandos do arquivo: arquivar o card com os descendentes e restaurar. */
export function archiveCommands(context: CommandContext): ArchiveCommands {
  const { commit } = context;

  return {
    archiveCard: (cardId) => {
      const at = new Date().toISOString();
      commit({
        update: (current) => archiveCard({ board: current, cardId, at }),
      });
    },
    restoreArchived: (entryId) =>
      commit({
        update: (current) => restoreArchived({ board: current, entryId }),
      }),
  };
}
