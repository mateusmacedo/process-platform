import type { StepState, StepStates } from '@/shared/process/step-marks';
import {
  isFilledText,
  isRecord,
  knownOption,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import { toProgress } from './step-progress-contract';

const STEP_STATES: readonly StepState[] = ['active', 'waiting', 'done'];

function exitKeyOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

function statesOf(value: unknown): Map<string, StepState> | null {
  if (!isRecord(value)) {
    return null;
  }
  const states = new Map<string, StepState>();
  for (const [stepRef, stored] of Object.entries(value)) {
    const state = knownOption({ value: stored, options: STEP_STATES });
    if (stepRef.trim() === '' || state === undefined) {
      return null;
    }
    states.set(stepRef, state);
  }
  return states;
}

/**
 * Lê o estado de cada etapa que o `run` devolve na execução (`stepStates`), na forma da simulação: o estado pelo
 * endereço da etapa, as saídas percorridas e o andamento dos Laços e dos "para cada". `null` quando o campo falta (a
 * execução gravada antes dele, ou antes do primeiro passo do workflow) ou sai do formato; aí o diagrama marca pela
 * linha do tempo.
 */
export function toRunStepStates(value: unknown): StepStates | null {
  if (!isRecord(value)) {
    return null;
  }
  const states = statesOf(value.states);
  const takenExits = listOf(value.takenExits ?? [], exitKeyOrNull);
  if (states === null || takenExits === null) {
    return null;
  }
  return {
    states,
    takenExits: new Set(takenExits),
    progress: toProgress(value.progress),
  };
}
