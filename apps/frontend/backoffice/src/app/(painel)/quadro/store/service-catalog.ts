import type {
  BoardDetails,
  CardTypeData,
  LabelData,
} from '@/shared/api/board-contract';
import { keepValid, type UnknownRecord } from '@/shared/process/stored-values';

import type {
  Board,
  BoardCardType,
  BoardProcess,
  BoardStartBinding,
} from '../model/board';
import { toStartBinding } from '../model/stored-bindings';
import { toProcesses } from '../model/stored-process';
import { fieldsOfSchema } from './card-type-fields';

/** O tipo do catálogo do serviço no formato da tela, com os campos lidos do esquema. */
export function cardTypeFromService(type: CardTypeData): BoardCardType {
  return {
    id: type.id,
    name: type.name,
    color: type.color,
    fields: fieldsOfSchema(type.fields),
    cardCount: type.cardCount,
  };
}

export function cardTypesOf(details: BoardDetails): BoardCardType[] {
  const types: BoardCardType[] = [];
  for (const type of details.cardTypes) {
    types.push(cardTypeFromService(type));
  }
  return types;
}

export interface WithCardTypeParams {
  readonly board: Board;
  readonly type: CardTypeData;
}

/** O quadro com o tipo como o serviço o devolveu: no lugar dele, ou no fim do catálogo, se é novo. */
export function withCardType({ board, type }: WithCardTypeParams): Board {
  const next = cardTypeFromService(type);
  const types = board.config.cardTypes ?? [];
  const known = types.some((item) => item.id === type.id);
  const cardTypes = known
    ? types.map((item) => (item.id === type.id ? next : item))
    : [...types, next];
  return { ...board, config: { ...board.config, cardTypes } };
}

export interface WithoutCardTypeParams {
  readonly board: Board;
  readonly typeId: string;
}

export function withoutCardType({
  board,
  typeId,
}: WithoutCardTypeParams): Board {
  const cardTypes = (board.config.cardTypes ?? []).filter(
    (item) => item.id !== typeId,
  );
  return { ...board, config: { ...board.config, cardTypes } };
}

export interface WithLabelParams {
  readonly board: Board;
  readonly label: LabelData;
}

/** O quadro com a etiqueta como o serviço a devolveu: no lugar dela, ou no fim do catálogo, se é nova. */
export function withLabel({ board, label }: WithLabelParams): Board {
  const next = { id: label.id, name: label.name, color: label.color };
  const known = board.labels.some((item) => item.id === label.id);
  const labels = known
    ? board.labels.map((item) => (item.id === label.id ? next : item))
    : [...board.labels, next];
  return { ...board, labels };
}

export interface WithoutLabelParams {
  readonly board: Board;
  readonly labelId: string;
}

/** O quadro sem a etiqueta no catálogo e nos cards já lidos, como o serviço faz. */
export function withoutLabel({ board, labelId }: WithoutLabelParams): Board {
  const labels = board.labels.filter((item) => item.id !== labelId);
  const lanes = board.lanes.map((lane) => ({
    ...lane,
    cards: lane.cards.map((card) =>
      card.labelIds?.includes(labelId)
        ? { ...card, labelIds: card.labelIds.filter((id) => id !== labelId) }
        : card,
    ),
  }));
  return { ...board, labels, lanes };
}

/** O que o campo de transição do quadro guarda: os inícios automáticos de processo e os roteiros deles. */
export interface LegacyBindings {
  readonly startBindings?: readonly BoardStartBinding[];
  readonly processes?: readonly BoardProcess[];
}

/** Lê o campo de transição do quadro com os leitores do que o quadro gravava; o item fora do formato fica de fora. */
export function legacyBindingsOf(value: UnknownRecord | null): LegacyBindings {
  if (value === null) {
    return {};
  }
  return {
    startBindings: keepValid({
      value: value.startBindings,
      parse: toStartBinding,
    }),
    processes: toProcesses(value.processes),
  };
}

/** O campo de transição do quadro a gravar; `null` quando não há nada, para o serviço tirar o campo. */
export function legacyBindingsValue(bindings: LegacyBindings): object | null {
  const startBindings = bindings.startBindings ?? [];
  const processes = bindings.processes ?? [];
  if (startBindings.length === 0 && processes.length === 0) {
    return null;
  }
  return { startBindings, processes };
}
