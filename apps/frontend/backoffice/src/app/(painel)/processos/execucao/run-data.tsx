import type { RunData } from '@/shared/api/run-contract';
import { processDataViews } from '@/shared/process/process-data';
import { ProcessDataList } from '@/shared/process/process-data-list';
import { versionSteps } from '@/shared/process/version-steps';

export interface RunDataProps {
  readonly run: RunData;
  /** O desenho da versão da execução, no texto em que o editor o publica. */
  readonly documentText: string;
  readonly workspaceId: string;
}

/** Os dados que cada etapa da execução deixou (etapa, campo e valor), com o botão de baixar os arquivos. */
export function RunDataList({
  run,
  documentText,
  workspaceId,
}: Readonly<RunDataProps>) {
  if (run.data === null || run.data.size === 0) {
    return null;
  }
  const steps = versionSteps(JSON.parse(documentText));
  return (
    <div className="mt-3">
      <ProcessDataList
        steps={processDataViews({ data: run.data, steps })}
        workspaceId={workspaceId}
      />
    </div>
  );
}
