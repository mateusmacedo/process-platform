import type {
  Board,
  BoardPerson,
  BoardRules,
  BoardStartBinding,
} from './board';
import { setDoneLane, setKeyPrefix } from './config';
import { setLimitLanes, usesLimit } from './lanes';
import { setPeople } from './people';
import { setRules } from './rules';
import { setStartBindings } from './start-bindings';

function samePeople(
  a: readonly BoardPerson[],
  b: readonly BoardPerson[],
): boolean {
  return (
    a.length === b.length &&
    a.every(
      (person, index) =>
        person.id === b[index]?.id && person.name === b[index]?.name,
    )
  );
}

export interface ConfigureBoardParams {
  readonly board: Board;
  readonly keyPrefix?: string;
  /** `null` tira a coluna de conclusão. */
  readonly doneLaneId?: string | null;
  readonly people?: readonly BoardPerson[];
  /** O conjunto inteiro das regras: a que não vier ligada fica desligada. */
  readonly rules?: BoardRules;
  /** Colunas que usam limite de cards; as outras perdem o limite e o bloqueio. */
  readonly limitLaneIds?: readonly string[];
  /** O conjunto inteiro dos inícios automáticos de processo. */
  readonly startBindings?: readonly BoardStartBinding[];
}

interface WithLimitLanesParams {
  readonly board: Board;
  readonly params: ConfigureBoardParams;
}

/**
 * As colunas com o recurso de limite como a janela pediu. WHY: trocar a coluna de conclusão também passa por aqui,
 * porque a coluna que vira a de conclusão perde o limite mesmo sem a lista de colunas na chamada.
 */
function withLimitLanes({ board, params }: WithLimitLanesParams): Board {
  if (params.limitLaneIds === undefined && params.doneLaneId === undefined) {
    return board;
  }
  const doneLaneId = board.config.doneLaneId;
  const current = board.lanes
    .filter((lane) => usesLimit({ lane, doneLaneId }))
    .map((lane) => lane.id);
  const lanes = setLimitLanes({
    lanes: board.lanes,
    laneIds: params.limitLaneIds ?? current,
    doneLaneId,
  });
  return lanes === board.lanes ? board : { ...board, lanes };
}

/**
 * Aplica a janela de configuração de uma vez, para valer como um passo só do desfazer. Campo ausente fica como está;
 * nada mudando, devolve o próprio `board`.
 */
export function configureBoard(params: ConfigureBoardParams): Board {
  const { board } = params;
  let config = board.config;
  if (params.keyPrefix !== undefined) {
    config = setKeyPrefix({ config, keyPrefix: params.keyPrefix });
  }
  if (params.doneLaneId !== undefined) {
    config = setDoneLane({
      config,
      laneIds: board.lanes.map((lane) => lane.id),
      doneLaneId: params.doneLaneId ?? undefined,
    });
  }
  if (params.rules !== undefined) {
    config = setRules({ config, rules: params.rules });
  }
  const configured = config === board.config ? board : { ...board, config };
  const limited = withLimitLanes({ board: configured, params });
  const next =
    params.startBindings === undefined
      ? limited
      : setStartBindings({ board: limited, bindings: params.startBindings });
  return params.people && !samePeople(params.people, board.config.people ?? [])
    ? setPeople({ board: next, people: params.people })
    : next;
}
