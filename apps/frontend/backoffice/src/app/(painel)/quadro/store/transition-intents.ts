import type { BoardPair } from '../model/activity-changes';
import type { Board, BoardCard, BoardLane } from '../model/board';
import { pruneProcesses } from '../model/board-processes';
import { doneRefusal } from '../model/done-guard';
import { guardRefusal } from '../model/lane-guard';
import { settleBoard } from '../model/reactions';
import type { BoardIntent } from './board-intents';

export interface SettleParams extends BoardPair {
  /** Instante da mudança, ISO 8601. */
  readonly at: string;
}

export interface TransitionIntentsParams extends BoardPair {
  /** Cards que já foram criados no serviço e não estavam em `before`; os outros cards novos ficam de fora. */
  readonly createdIds?: ReadonlySet<string>;
}

interface CardSpot {
  readonly card: BoardCard;
  readonly lane: BoardLane;
}

function cardSpots(board: Board): ReadonlyMap<string, CardSpot> {
  const spots = new Map<string, CardSpot>();
  for (const lane of board.lanes) {
    for (const card of lane.cards) {
      spots.set(card.id, { card, lane });
    }
  }
  return spots;
}

interface WithRulesParams {
  readonly board: Board;
  readonly rules: Board['config']['rules'];
}

function withRules({ board, rules }: WithRulesParams): Board {
  return { ...board, config: { ...board.config, rules } };
}

/**
 * O quadro com as reações que ainda rodam no navegador até o serviço de execução assumir os processos: o início
 * automático, a etapa concluída pelo card filho, os marcos e o processo concluído que leva o card à conclusão. A regra
 * de o último filho levar o pai é do serviço `board`, e fica de fora.
 */
export function settleTransition(params: SettleParams): Board {
  const rules = params.after.config.rules;
  const browserRules = { ...rules, parentFollowsChildren: false };
  const settled = settleBoard({
    before: withRules({ board: params.before, rules: browserRules }),
    after: withRules({ board: params.after, rules: browserRules }),
    at: params.at,
  });
  return pruneProcesses(withRules({ board: settled, rules }));
}

/**
 * A recusa que ainda é conferida no navegador: a coluna protegida por um vínculo de processo e o card com processo em
 * andamento que entraria na coluna de conclusão. As outras barreiras são do serviço `board`.
 */
export function transitionRefusal(pair: BoardPair): string | undefined {
  const processRule = {
    doneWaitsProcess: pair.after.config.rules?.doneWaitsProcess,
  };
  return (
    guardRefusal(pair) ??
    doneRefusal({
      before: withRules({ board: pair.before, rules: processRule }),
      after: withRules({ board: pair.after, rules: processRule }),
    })
  );
}

function bindingsOf(board: Board): string {
  return JSON.stringify({
    startBindings: board.config.startBindings ?? [],
    processes: board.processes ?? [],
  });
}

/** Os roteiros e os inícios automáticos mudaram de conteúdo; a lista refeita com os mesmos itens não conta. */
function bindingsChanged(pair: BoardPair): boolean {
  return bindingsOf(pair.before) !== bindingsOf(pair.after);
}

function cardMove(spot: CardSpot): BoardIntent {
  const ids = spot.lane.cards.map((card) => card.id);
  const beforeCardId = ids[ids.indexOf(spot.card.id) + 1];
  return {
    kind: 'move-card',
    cardId: spot.card.id,
    columnId: spot.lane.id,
    beforeCardId,
  };
}

interface KnownCardIntentsParams {
  readonly spot: CardSpot;
  readonly previous: CardSpot;
}

function knownCardIntents({
  spot,
  previous,
}: KnownCardIntentsParams): BoardIntent[] {
  const { card } = spot;
  const intents: BoardIntent[] = [];
  if (card.process !== previous.card.process) {
    intents.push({
      kind: 'card-process',
      cardId: card.id,
      process: card.process ?? null,
    });
  }
  if (card.stepOf !== previous.card.stepOf) {
    intents.push({
      kind: 'card-step-of',
      cardId: card.id,
      stepOf: card.stepOf ?? null,
    });
  }
  if (spot.lane.id !== previous.lane.id) {
    intents.push(cardMove(spot));
  }
  return intents;
}

function createdCardIntents(card: BoardCard): BoardIntent[] {
  const intents: BoardIntent[] = [];
  if (card.process) {
    intents.push({
      kind: 'card-process',
      cardId: card.id,
      process: card.process,
    });
  }
  if (card.stepOf) {
    intents.push({
      kind: 'card-step-of',
      cardId: card.id,
      stepOf: card.stepOf,
    });
  }
  return intents;
}

/**
 * Os comandos que levam ao serviço o que o motor de processos do navegador mudou no quadro: os roteiros e os inícios
 * automáticos, a execução e a ligação com a etapa de cada card e o card que ele mudou de coluna.
 */
export function transitionIntents(
  params: TransitionIntentsParams,
): BoardIntent[] {
  const intents: BoardIntent[] = [];
  if (bindingsChanged(params)) {
    intents.push({
      kind: 'legacy-bindings',
      startBindings: params.after.config.startBindings ?? [],
      processes: params.after.processes ?? [],
    });
  }
  const previousSpots = cardSpots(params.before);
  for (const spot of cardSpots(params.after).values()) {
    const previous = previousSpots.get(spot.card.id);
    if (previous) {
      intents.push(...knownCardIntents({ spot, previous }));
      continue;
    }
    if (params.createdIds?.has(spot.card.id)) {
      intents.push(...createdCardIntents(spot.card));
    }
  }
  return intents;
}
