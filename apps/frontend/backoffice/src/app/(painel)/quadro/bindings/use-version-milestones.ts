import { useCallback, useEffect, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import { processErrorMessage } from '@/shared/api/process-errors';
import {
  type ProcessStart,
  processStarts,
} from '@/shared/process/process-starts';

import { versionMilestones } from './version-milestones';

/** Os marcos e os Inícios da versão escolhida, ou por que ainda não se sabe. */
export type MilestonesReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | {
      readonly kind: 'ready';
      readonly milestones: readonly string[];
      /** Os Inícios do canvas principal. */
      readonly starts: readonly ProcessStart[];
    };

export interface VersionMilestonesParams {
  readonly workspaceId: string;
  readonly processId: string;
  /** `0` sem versão escolhida: nenhum marco. */
  readonly version: number;
}

export interface VersionMilestonesState {
  readonly reading: MilestonesReading;
  readonly retry: () => void;
}

const LOADING: MilestonesReading = { kind: 'loading' };
const NONE: MilestonesReading = { kind: 'ready', milestones: [], starts: [] };

/** Lê o desenho da versão escolhida e tira dele os marcos e os Inícios; trocar a versão relê. */
export function useVersionMilestones(
  params: VersionMilestonesParams,
): VersionMilestonesState {
  const { workspaceId, processId, version } = params;
  const { processes } = usePanelApi();
  const [reading, setReading] = useState<MilestonesReading>(LOADING);
  const [attempt, setAttempt] = useState(0);

  // biome-ignore lint/correctness/useExhaustiveDependencies: `attempt` só pede a releitura
  useEffect(() => {
    if (processId === '' || version === 0) {
      setReading(NONE);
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
            ? {
                kind: 'ready',
                milestones: versionMilestones(result.value.document),
                starts: processStarts(result.value.document),
              }
            : { kind: 'failed', message: processErrorMessage(result.error) },
        );
      });
    return () => {
      current = false;
    };
  }, [processes, workspaceId, processId, version, attempt]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  return { reading, retry };
}
