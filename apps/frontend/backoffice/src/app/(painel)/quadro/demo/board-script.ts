import { tokenAt } from '@/shared/process/engine-test-kit';
import type { FieldValues } from '@/shared/process/fields';
import type { Board, BoardProcess } from '../model/board';
import { applyChange } from '../model/board-change';
import { moveCardToLane } from '../model/cards';
import { addComment } from '../model/comments';
import { startHistory } from '../model/history';
import {
  advanceProcess,
  type ProcessChange,
  startProcess,
} from '../model/process-run';
import { cardOf, runOf } from '../model/process-test-data';
import { delegateStep } from '../model/step-delegation';

/** Uma mudança do roteiro de demonstração: quando aconteceu e o que ela faz com o quadro. */
export interface ScriptStep {
  /** Instante da mudança, ISO 8601. */
  readonly at: string;
  readonly update: (board: Board) => Board | ProcessChange;
}

export interface RunScriptParams {
  readonly start: Board;
  readonly steps: readonly ScriptStep[];
}

/**
 * Aplica as mudanças em ordem, como a tela faz: cada uma passa pelas regras do quadro e deixa o registro dela no
 * histórico dos cards. A mudança recusada, ou que não muda nada, interrompe com erro: o quadro de demonstração não
 * pode encolher em silêncio.
 */
export function runScript({ start, steps }: RunScriptParams): Board {
  let history = startHistory(start);
  for (const step of steps) {
    const result = step.update(history.present);
    if ('ok' in result && !result.ok) {
      throw new Error(`${step.at}: ${result.message}`);
    }
    const next = 'ok' in result ? result.board : result;
    const after = applyChange({ history, next, log: true, at: step.at });
    if (after === history) {
      throw new Error(`${step.at}: a mudança não valeu.`);
    }
    history = after;
  }
  return history.present;
}

interface TokenIdParams {
  readonly board: Board;
  readonly cardId: string;
  readonly stepRef: string;
}

/** Ficha do card parada na etapa. */
function tokenId({ board, cardId, stepRef }: TokenIdParams): string {
  const run = runOf(cardOf({ board, cardId }));
  return tokenAt({ run, stepRef }).id;
}

interface CardStep {
  readonly at: string;
  readonly cardId: string;
  /** Nome de quem agiu, como fica na trilha da execução. */
  readonly by: string;
}

export interface StartedParams extends CardStep {
  readonly process: BoardProcess;
}

/** O card começa a executar a versão publicada do processo. */
export function started(params: StartedParams): ScriptStep {
  const { at, cardId, by, process } = params;
  return {
    at,
    update: (board) => startProcess({ board, cardId, process, at, by }),
  };
}

interface StepAction extends CardStep {
  /** Endereço da etapa; dentro de um subprocesso, `subprocesso/etapa`. */
  readonly stepRef: string;
  readonly note?: string;
  /** Valores dos campos da etapa, pelo id do campo, como a pessoa os digita. */
  readonly values?: FieldValues;
}

/** A pessoa conclui a etapa. */
export function completed(params: StepAction): ScriptStep {
  const { at, cardId, by, stepRef, note, values } = params;
  return {
    at,
    update: (board) =>
      advanceProcess({
        board,
        cardId,
        at,
        by,
        action: {
          kind: 'complete',
          tokenId: tokenId({ board, cardId, stepRef }),
          note,
          values,
        },
      }),
  };
}

export interface ChoseParams extends StepAction {
  /** Saídas escolhidas: o ramo da decisão, o parecer da aprovação ou o desfecho da espera. */
  readonly exitIds: readonly string[];
}

/** A pessoa escolhe por onde a etapa segue. */
export function chose(params: ChoseParams): ScriptStep {
  const { at, cardId, by, stepRef, exitIds, note, values } = params;
  return {
    at,
    update: (board) =>
      advanceProcess({
        board,
        cardId,
        at,
        by,
        action: {
          kind: 'choose',
          tokenId: tokenId({ board, cardId, stepRef }),
          exitIds,
          note,
          values,
        },
      }),
  };
}

export interface RaisedParams extends StepAction {
  /** Id do evento de exceção preso à etapa. */
  readonly eventId: string;
}

/** A exceção presa à etapa é acionada. */
export function raised(params: RaisedParams): ScriptStep {
  const { at, cardId, by, stepRef, eventId, note } = params;
  return {
    at,
    update: (board) =>
      advanceProcess({
        board,
        cardId,
        at,
        by,
        action: {
          kind: 'raise',
          tokenId: tokenId({ board, cardId, stepRef }),
          eventId,
          note,
        },
      }),
  };
}

export interface DelegatedParams extends CardStep {
  readonly stepRef: string;
  /** Id do card filho que passa a executar a etapa. */
  readonly newId: string;
}

/** A etapa é entregue a um card filho novo. */
export function delegated(params: DelegatedParams): ScriptStep {
  const { at, cardId, by, stepRef, newId } = params;
  return {
    at,
    update: (board) =>
      delegateStep({
        board,
        cardId,
        tokenId: tokenId({ board, cardId, stepRef }),
        newId,
        at,
        by,
      }),
  };
}

export interface MovedParams {
  readonly at: string;
  readonly cardId: string;
  /** Coluna de destino; o card vai para o fim dela. */
  readonly laneId: string;
}

/** A pessoa leva o card para outra coluna. */
export function moved(params: MovedParams): ScriptStep {
  const { at, cardId, laneId } = params;
  return {
    at,
    update: (board) => ({
      ...board,
      lanes: moveCardToLane({ lanes: board.lanes, cardId, laneId }),
    }),
  };
}

export interface CommentedParams {
  readonly at: string;
  readonly cardId: string;
  readonly author: string;
  readonly text: string;
}

export function commented(params: CommentedParams): ScriptStep {
  const { at, cardId, author, text } = params;
  return {
    at,
    update: (board) => ({
      ...board,
      lanes: addComment({
        lanes: board.lanes,
        cardId,
        comment: { at, author, text },
      }),
    }),
  };
}
