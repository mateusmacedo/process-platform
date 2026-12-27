import { useState } from 'react';

import type { SimulationChoice } from './model/simulation-choices';
import type { TypedPayload } from './model/typed-payload';

interface StartDraft {
  /** Ausente enquanto a pessoa não troca a primeira escolha. */
  readonly key?: string;
  readonly typed: TypedPayload;
}

const UNTOUCHED: StartDraft = { typed: {} };

export interface StartChoice {
  readonly chosen: SimulationChoice | undefined;
  readonly typed: TypedPayload;
  /** Troca o Início e esquece o que foi digitado para o anterior. */
  readonly choose: (key: string) => void;
  readonly type: (typed: TypedPayload) => void;
  /** Volta à primeira escolha, sem nada digitado. */
  readonly reset: () => void;
}

/**
 * Por onde a pessoa quer começar a simulação e o que ela digitou para o evento.
 *
 * WHY: fica na janela, e não no formulário. O `CModal` do CoreUI monta o conteúdo no lugar e, logo depois, de novo no
 * `body`: o estado guardado dentro dele se perde nessa troca.
 */
export function useStartChoice(
  choices: readonly SimulationChoice[],
): StartChoice {
  const [draft, setDraft] = useState(UNTOUCHED);
  return {
    chosen: choices.find(({ key }) => key === draft.key) ?? choices[0],
    typed: draft.typed,
    choose: (key) => setDraft({ key, typed: {} }),
    type: (typed) => setDraft((before) => ({ ...before, typed })),
    reset: () => setDraft(UNTOUCHED),
  };
}
