import type { BoardCommands, UpdateCardTypeChange } from '../board-commands';
import {
  cardTypesOf,
  createCardType,
  nextCardTypeId,
  removeCardType,
  setCardType,
  updateCardType,
} from '../model/card-types';
import type { CommandContext } from './command-context';

export type CardTypeCommands = Pick<
  BoardCommands,
  'setCardType' | 'createCardType' | 'updateCardType' | 'removeCardType'
>;

/** Chave que junta a digitação seguida do nome do tipo num passo só do desfazer. */
function renameKey(change: UpdateCardTypeChange): string | undefined {
  if (change.patch.name === undefined) {
    return undefined;
  }
  return `card-type:${change.typeId}`;
}

/** Comandos dos tipos de card: trocar o tipo do card, criar, editar e excluir do catálogo. */
export function cardTypeCommands(context: CommandContext): CardTypeCommands {
  const { board, commit, commitLanes } = context;

  return {
    setCardType: (change) =>
      commitLanes({
        update: (lanes) => setCardType({ lanes, ...change }),
      }),
    createCardType: (input) => {
      const cardType = {
        id: nextCardTypeId(cardTypesOf(board)),
        name: input.name,
        color: input.color,
      };
      // NOTE: nome vazio ou repetido não cria nada; o teste é feito aqui para devolver `undefined` a quem pediu.
      if (createCardType({ board, cardType }) === board) {
        return Promise.resolve(undefined);
      }
      commit({
        update: (current) => createCardType({ board: current, cardType }),
      });
      return Promise.resolve(cardType.id);
    },
    updateCardType: (change) =>
      commit({
        update: (current) => updateCardType({ board: current, ...change }),
        key: renameKey(change),
      }),
    removeCardType: (typeId) =>
      commit({
        update: (current) => removeCardType({ board: current, typeId }),
      }),
  };
}
