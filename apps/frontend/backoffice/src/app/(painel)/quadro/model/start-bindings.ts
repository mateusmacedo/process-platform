import { cleanGuards, sameGuards } from './binding-guards';
import type { Board, BoardCard, BoardStartBinding } from './board';
import { cardTypesOf, DEFAULT_CARD_TYPE_NAME } from './card-types';
import { nextId } from './ids';
import { cleanMilestones, sameMilestones } from './milestones';
import { startProcess } from './process-run';
import { DEFAULT_TYPE_KEY } from './search';

/** Quem aparece na trilha da execução que o quadro iniciou sozinho. */
export const BINDING_AUTHOR = 'Início automático do quadro';

export function nextBindingId(bindings: readonly BoardStartBinding[]): string {
  return nextId({ prefix: 'start', taken: bindings.map((item) => item.id) });
}

/** A coluna e o tipo do vínculo, para dizer se dois vínculos são o mesmo gatilho. */
export function bindingTrigger(
  binding: Pick<BoardStartBinding, 'laneId' | 'typeKey'>,
): string {
  return `${binding.laneId}\n${binding.typeKey ?? '*'}`;
}

/**
 * Vínculos que valem: a coluna existe e não é a de conclusão, e o tipo é qualquer um, o padrão ou um do catálogo. O
 * que deixou de valer (coluna excluída, tipo excluído, coluna que virou a de conclusão) fica parado até sair na
 * próxima gravação da configuração.
 */
export function activeBindings(board: Board): readonly BoardStartBinding[] {
  const bindings = board.config.startBindings ?? [];
  if (bindings.length === 0) {
    return bindings;
  }
  const laneIds = new Set(board.lanes.map((lane) => lane.id));
  const typeIds = new Set(cardTypesOf(board).map((type) => type.id));
  return bindings.filter((binding) => {
    const { typeKey, laneId } = binding;
    const knownType =
      typeKey === undefined ||
      typeKey === DEFAULT_TYPE_KEY ||
      typeIds.has(typeKey);
    const usableLane =
      laneIds.has(laneId) && laneId !== board.config.doneLaneId;
    return knownType && usableLane;
  });
}

interface TypeKeyOfParams {
  readonly board: Board;
  readonly card: Pick<BoardCard, 'typeId'>;
}

/** Chave do tipo do card nos vínculos: o id do catálogo ou, sem tipo conhecido, a do tipo padrão. */
function typeKeyOf(params: TypeKeyOfParams): string {
  const { board, card } = params;
  const known = cardTypesOf(board).some((type) => type.id === card.typeId);
  return known && card.typeId !== undefined ? card.typeId : DEFAULT_TYPE_KEY;
}

export interface BindingForParams {
  readonly board: Board;
  readonly card: Pick<BoardCard, 'typeId'>;
  readonly laneId: string;
}

/** O início automático do card naquela coluna: o do tipo dele vence o de qualquer tipo. */
export function bindingFor(
  params: BindingForParams,
): BoardStartBinding | undefined {
  const { board, card, laneId } = params;
  const inLane = activeBindings(board).filter(
    (binding) => binding.laneId === laneId,
  );
  if (inLane.length === 0) {
    return undefined;
  }
  const key = typeKeyOf({ board, card });
  return (
    inLane.find((binding) => binding.typeKey === key) ??
    inLane.find((binding) => binding.typeKey === undefined)
  );
}

export interface BindingsOfCardParams {
  readonly board: Board;
  readonly card: Pick<BoardCard, 'typeId'>;
}

/** Vínculos que valem para o card: os do tipo dele e os de qualquer tipo. */
export function bindingsOfCard(
  params: BindingsOfCardParams,
): readonly BoardStartBinding[] {
  const key = typeKeyOf(params);
  return activeBindings(params.board).filter(
    (binding) => binding.typeKey === undefined || binding.typeKey === key,
  );
}

export interface BindingOfRunParams {
  readonly board: Board;
  readonly card: Pick<BoardCard, 'typeId' | 'process'>;
}

/**
 * O vínculo que rege a execução do card: o da mesma versão do processo, e o do tipo do card vence o de qualquer tipo.
 * Vale também para a execução iniciada pela pessoa, e não só para a que o quadro iniciou.
 */
export function bindingOfRun(
  params: BindingOfRunParams,
): BoardStartBinding | undefined {
  const { board, card } = params;
  const run = card.process;
  if (run === undefined) {
    return undefined;
  }
  const sameVersion = activeBindings(board).filter(
    (binding) =>
      binding.process.definitionId === run.definitionId &&
      binding.process.version === run.version,
  );
  if (sameVersion.length === 0) {
    return undefined;
  }
  const key = typeKeyOf({ board, card });
  return (
    sameVersion.find((binding) => binding.typeKey === key) ??
    sameVersion.find((binding) => binding.typeKey === undefined)
  );
}

export interface BindingTextParams {
  readonly board: Pick<Board, 'lanes' | 'config'>;
  readonly binding: BoardStartBinding;
}

/** O vínculo em uma frase, como "Card do tipo Pedido que entra em Em andamento inicia Pedido de compra (versão 2)". */
export function bindingText({ board, binding }: BindingTextParams): string {
  const lane = board.lanes.find((candidate) => candidate.id === binding.laneId);
  const type = cardTypesOf(board).find((item) => item.id === binding.typeKey);
  let who = 'Qualquer card';
  if (binding.typeKey === DEFAULT_TYPE_KEY) {
    who = `Card do tipo ${DEFAULT_CARD_TYPE_NAME}`;
  } else if (binding.typeKey !== undefined) {
    who = `Card do tipo ${type?.name ?? 'excluído'}`;
  }
  const { name, version } = binding.process;
  return `${who} que entra em ${lane?.title ?? 'coluna excluída'} inicia ${name} (versão ${version})`;
}

export interface StartBoundParams {
  /** O quadro de antes da mudança. */
  readonly before: Board;
  /** O quadro com a mudança pedida. */
  readonly after: Board;
  /** Data e hora da mudança, ISO 8601. */
  readonly at: string;
}

/**
 * Inicia o processo dos cards que a mudança pôs numa coluna com início automático. WHY: é avaliado sobre a mudança
 * pedida, antes das reações do quadro, para o movimento que uma regra faz não iniciar processo. O card criado por um
 * processo para executar uma etapa (`stepOf`) também fica de fora: quem o criou não foi uma pessoa.
 */
export function startBoundProcesses(params: StartBoundParams): Board {
  const { before, after, at } = params;
  if (activeBindings(after).length === 0) {
    return after;
  }
  const previousLane = new Map<string, string>();
  for (const lane of before.lanes) {
    for (const card of lane.cards) {
      previousLane.set(card.id, lane.id);
    }
  }
  let board = after;
  for (const lane of after.lanes) {
    for (const card of lane.cards) {
      const entered = previousLane.get(card.id) !== lane.id;
      const free =
        card.process?.status !== 'running' && card.stepOf === undefined;
      if (!entered || !free) {
        continue;
      }
      const binding = bindingFor({ board: after, card, laneId: lane.id });
      if (binding === undefined) {
        continue;
      }
      const started = startProcess({
        board,
        cardId: card.id,
        process: binding.process,
        at,
        by: BINDING_AUTHOR,
      });
      if (started.ok) {
        board = started.board;
      }
    }
  }
  return board;
}

function sameBinding(
  a: BoardStartBinding,
  b: BoardStartBinding | undefined,
): boolean {
  return (
    b !== undefined &&
    a.id === b.id &&
    bindingTrigger(a) === bindingTrigger(b) &&
    a.process.definitionId === b.process.definitionId &&
    a.process.version === b.process.version &&
    sameMilestones(a.milestones, b.milestones) &&
    sameGuards(a.guardedLaneIds, b.guardedLaneIds)
  );
}

export interface SetStartBindingsParams {
  readonly board: Board;
  readonly bindings: readonly BoardStartBinding[];
}

/**
 * Grava os inícios automáticos: só em coluna que existe e não é a de conclusão, e um por coluna e tipo (o primeiro
 * fica). De cada um ficam só os marcos da versão vinculada com coluna que existe e as colunas protegidas que existem
 * e não são a de entrada. Nada mudando, devolve o próprio `board`.
 */
export function setStartBindings(params: SetStartBindingsParams): Board {
  const { board, bindings } = params;
  const usable = activeBindings({
    ...board,
    config: { ...board.config, startBindings: bindings },
  });
  const seen = new Set<string>();
  const clean: BoardStartBinding[] = [];
  for (const binding of usable) {
    const trigger = bindingTrigger(binding);
    if (!seen.has(trigger)) {
      seen.add(trigger);
      const milestones = cleanMilestones({ lanes: board.lanes, binding });
      const guardedLaneIds = cleanGuards({ lanes: board.lanes, binding });
      clean.push({ ...binding, milestones, guardedLaneIds });
    }
  }
  const current = board.config.startBindings ?? [];
  const unchanged =
    clean.length === current.length &&
    clean.every((binding, index) => sameBinding(binding, current[index]));
  if (unchanged) {
    return board;
  }
  return {
    ...board,
    config: {
      ...board.config,
      startBindings: clean.length > 0 ? clean : undefined,
    },
  };
}
