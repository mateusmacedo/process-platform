'use client';

import type { RunData } from '@/shared/api/run-contract';
import { processDataViews } from '@/shared/process/process-data';
import { ProcessDataList } from '@/shared/process/process-data-list';

import { useVersionSteps } from './use-version-steps';

export interface ProcessDataSectionProps {
  readonly run: RunData;
  readonly workspaceId: string;
}

/**
 * Os "Dados do processo" da execução do card: o que o `run` devolve em `data`, com o nome de cada etapa e o rótulo de
 * cada campo tirados do desenho da versão da execução. Sem dado, nada aparece.
 */
export function ProcessDataSection({
  run,
  workspaceId,
}: Readonly<ProcessDataSectionProps>) {
  const hasData = run.data !== null && run.data.size > 0;
  const reading = useVersionSteps({
    workspaceId,
    processId: run.processId,
    version: run.processVersion,
    enabled: hasData,
  });
  if (run.data === null || !hasData || reading.kind === 'loading') {
    return null;
  }
  const steps = processDataViews({ data: run.data, steps: reading.steps });
  return <ProcessDataList steps={steps} workspaceId={workspaceId} />;
}
