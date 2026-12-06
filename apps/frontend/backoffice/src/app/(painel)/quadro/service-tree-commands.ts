import type { BoardCommands } from './board-commands';
import type { ServiceCommandKit } from './service-command-kit';

/** O lugar do card entre os outros: pai, cópias, arquivo, bloqueios e relações com cards de outros quadros. */
export type ServiceTreeCommands = Pick<
  BoardCommands,
  | 'setParent'
  | 'duplicateCard'
  | 'duplicateCardTree'
  | 'archiveCard'
  | 'restoreArchived'
  | 'addBlocker'
  | 'removeBlocker'
  | 'addRelation'
  | 'removeRelation'
>;

/**
 * Os comandos da hierarquia e das ligações do card no serviço `board`. A relação é gravada nas duas pontas pelo próprio
 * serviço, numa transação; a cópia leva os descendentes.
 */
export function serviceTreeCommands(
  kit: ServiceCommandKit,
): ServiceTreeCommands {
  const { fire, create, sender } = kit;
  return {
    setParent: ({ cardId, parentId }) =>
      fire({ kind: 'parent', cardId, parentId: parentId ?? null }),
    duplicateCard: (cardId) => create({ kind: 'copy-card', cardId }),
    duplicateCardTree: (cardId) => create({ kind: 'copy-card', cardId }),
    archiveCard: (cardId) => fire({ kind: 'archive-card', cardId }),
    restoreArchived: (entryId) =>
      fire({ kind: 'restore-card', cardId: entryId }),
    addBlocker: async ({ cardId, blockerId }) => {
      const outcome = await sender.store.send({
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
  };
}
