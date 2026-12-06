import type { BoardCommands } from './board-commands';
import type { ServiceCommandKit } from './service-command-kit';

/** O catálogo do quadro: etiquetas e tipos de card. */
export type ServiceCatalogCommands = Pick<
  BoardCommands,
  | 'createLabel'
  | 'updateLabel'
  | 'removeLabel'
  | 'createCardType'
  | 'updateCardType'
  | 'removeCardType'
>;

/** Os comandos do catálogo no serviço `board`: o que cria espera o id do serviço. */
export function serviceCatalogCommands(
  kit: ServiceCommandKit,
): ServiceCatalogCommands {
  const { fire, create } = kit;
  return {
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
  };
}
