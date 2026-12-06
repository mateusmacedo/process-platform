import type { ProblemField } from '@/shared/api/problem';

import type {
  BoardCommands,
  CardTypeFieldsRefusal,
  UpdateCardTypeChange,
} from '../board-commands';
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
  | 'setCardType'
  | 'setCardFields'
  | 'createCardType'
  | 'updateCardType'
  | 'defineCardTypeFields'
  | 'removeCardType'
>;

const NO_REFUSED_FIELDS: readonly ProblemField[] = [];

// NOTE: os tipos do quadro guardado como documento não têm campos; a tela não oferece o que gravar.
function noCardFields(): Promise<readonly ProblemField[]> {
  return Promise.resolve(NO_REFUSED_FIELDS);
}

// NOTE: pelo mesmo motivo, a janela de tipos não oferece os campos do tipo no quadro guardado como documento.
function noTypeFields(): Promise<CardTypeFieldsRefusal | undefined> {
  return Promise.resolve(undefined);
}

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
    setCardFields: noCardFields,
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
    defineCardTypeFields: noTypeFields,
    removeCardType: (typeId) =>
      commit({
        update: (current) => removeCardType({ board: current, typeId }),
      }),
  };
}
