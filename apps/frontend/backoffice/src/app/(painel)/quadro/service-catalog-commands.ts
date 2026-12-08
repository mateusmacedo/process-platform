import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import type { BoardCommands } from './board-commands';
import type { CardTypeFieldsRefusal } from './catalog-changes';
import { type ServiceCommandKit, typedText } from './service-command-kit';
import type { IntentOutcome } from './store/board-intents';

/** O catálogo do quadro: etiquetas e tipos de card. */
export type ServiceCatalogCommands = Pick<
  BoardCommands,
  | 'createLabel'
  | 'updateLabel'
  | 'removeLabel'
  | 'createCardType'
  | 'updateCardType'
  | 'defineCardTypeFields'
  | 'removeCardType'
>;

/**
 * A recusa dos campos do tipo para a janela, que marca cada ponto no formulário: com pontos recusados, a frase do
 * `invalid_input` sem os caminhos do esquema; sem eles, a frase do `code`.
 */
function typeFieldsRefusal(
  outcome: IntentOutcome,
): CardTypeFieldsRefusal | undefined {
  if (outcome.kind !== 'refused') {
    return undefined;
  }
  const fields = outcome.fields ?? [];
  if (fields.length === 0) {
    return { message: outcome.message, fields };
  }
  return { message: BOARD_ERROR_MESSAGES.invalid_input, fields };
}

/** Os comandos do catálogo no serviço `board`: o que cria espera o id do serviço. */
export function serviceCatalogCommands(
  kit: ServiceCommandKit,
): ServiceCatalogCommands {
  const { fire, create, sender } = kit;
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
    updateLabel: ({ labelId, patch }) => {
      const name = typedText(patch.name);
      if (name === undefined && patch.color === undefined) {
        return;
      }
      fire({ kind: 'edit-label', labelId, name, color: patch.color });
    },
    removeLabel: (labelId) => fire({ kind: 'remove-label', labelId }),
    createCardType: ({ name, color }) => {
      if (!name.trim()) {
        return Promise.resolve(undefined);
      }
      return create({ kind: 'add-card-type', name, color });
    },
    updateCardType: ({ typeId, patch }) => {
      const name = typedText(patch.name);
      if (name === undefined && patch.color === undefined) {
        return;
      }
      fire({ kind: 'edit-card-type', typeId, name, color: patch.color });
    },
    defineCardTypeFields: async ({ typeId, fields }) => {
      const outcome = await sender.store.send({
        kind: 'card-type-fields',
        typeId,
        fields,
      });
      return typeFieldsRefusal(outcome);
    },
    removeCardType: (typeId) => fire({ kind: 'remove-card-type', typeId }),
  };
}
