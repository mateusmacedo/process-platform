import type {
  ExitKey,
  StepRef,
  StepState,
  StepStates,
} from '@/shared/process/step-marks';
import {
  isFilledText,
  isRecord,
  knownOption,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';

const STEP_STATES: readonly StepState[] = ['active', 'waiting', 'done'];

function exitKeyOrNull(value: unknown): ExitKey | null {
  return isFilledText(value) ? value : null;
}

function statesOf(value: unknown): Map<StepRef, StepState> | null {
  if (!isRecord(value)) {
    return null;
  }
  const states = new Map<StepRef, StepState>();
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
 * endereço da etapa e as saídas percorridas. `null` quando o campo falta (a execução gravada antes dele, ou antes do
 * primeiro passo do workflow) ou sai do formato; aí o diagrama marca pela linha do tempo.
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
  return { states, takenExits: new Set(takenExits) };
}
