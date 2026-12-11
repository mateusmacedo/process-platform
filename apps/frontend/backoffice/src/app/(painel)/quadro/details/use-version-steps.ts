import { useEffect, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { StepRef } from '@/shared/process/step-marks';

import { type VersionStep, versionSteps } from './version-steps';

/** As etapas da versão da execução, ou a leitura ainda em curso. */
export type VersionStepsReading =
  | { readonly kind: 'loading' }
  | {
      readonly kind: 'ready';
      readonly steps: ReadonlyMap<StepRef, VersionStep>;
    };

export interface UseVersionStepsParams {
  readonly workspaceId: string;
  readonly processId: string;
  readonly version: number;
  /** Sem dados para nomear, a versão não é lida. */
  readonly enabled: boolean;
}

const LOADING: VersionStepsReading = { kind: 'loading' };

/** WHY: sem o desenho (a leitura falhou ou falta a permissão de ver processos), a lista mostra o endereço e a chave. */
const WITHOUT_DOCUMENT: VersionStepsReading = {
  kind: 'ready',
  steps: new Map(),
};

/** Lê o desenho da versão da execução e tira dele o nome e os campos de cada etapa; trocar a versão relê. */
export function useVersionSteps(
  params: UseVersionStepsParams,
): VersionStepsReading {
  const { workspaceId, processId, version, enabled } = params;
  const { processes } = usePanelApi();
  const [reading, setReading] = useState<VersionStepsReading>(LOADING);

  useEffect(() => {
    if (!enabled) {
      return;
    }
    let current = true;
    setReading(LOADING);
    void processes
      .readVersion({ workspaceId, processId, version })
      .then((result) => {
        if (!current) {
          return;
        }
        setReading(
          result.ok
            ? { kind: 'ready', steps: versionSteps(result.value.document) }
            : WITHOUT_DOCUMENT,
        );
      });
    return () => {
      current = false;
    };
  }, [processes, workspaceId, processId, version, enabled]);

  return reading;
}
