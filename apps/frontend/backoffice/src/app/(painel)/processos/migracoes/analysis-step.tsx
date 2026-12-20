import { CAlert } from '@coreui/react';
import { useEffect, useState } from 'react';
import type { MigrationApi } from '@/shared/api/migration-api';
import type {
  MigrationBatch,
  MigrationPlan,
} from '@/shared/api/migration-contract';
import { AnalysisStepPanel } from './analysis-step-panel';
import { useStartBatch } from './analysis-step-start-batch';
import { useAnalysis } from './analysis-step-use-analysis';
import { BatchProgress } from './batch-progress';
import { ConfirmDialog } from './confirm-dialog';
import { toggleRunSelection } from './report-selection';
import { ReportView } from './report-view';
import type { CardTitleReader } from './use-card-titles';
import type { NodeOption } from './version-nodes';

export interface AnalysisStepProps {
  readonly workspaceId: string;
  readonly plan: MigrationPlan;
  readonly api: MigrationApi;
  readonly stepNodes: readonly NodeOption[];
  readonly readCard: CardTitleReader;
}

/** A etapa da migração do plano: análise, relatório, confirmação e acompanhamento do lote. */
export function AnalysisStep(props: AnalysisStepProps) {
  const { workspaceId, plan, api, stepNodes, readCard } = props;
  const analysis = useAnalysis({ workspaceId, plan, api });
  const [selected, setSelected] = useState<readonly string[]>([]);
  const [confirming, setConfirming] = useState(false);
  const [expired, setExpired] = useState(false);
  const [batch, setBatch] = useState<MigrationBatch | null>(null);
  const report = analysis.phase === 'ready' ? analysis.analysis : null;

  const startBatch = useStartBatch({
    workspaceId,
    plan,
    api,
    analysisId: report?.id ?? '',
    onStarted: (started) => {
      setBatch(started);
      setConfirming(false);
    },
  });
  const { refusal } = startBatch;

  useEffect(() => {
    if (refusal?.kind === 'stale') {
      setExpired(true);
      setConfirming(false);
    }
  }, [refusal]);

  if (batch !== null) {
    return (
      <BatchProgress workspaceId={workspaceId} api={api} initial={batch} />
    );
  }
  if (report === null || expired) {
    return (
      <AnalysisStepPanel
        phase={analysis.phase}
        error={analysis.error}
        failureNote={analysis.analysis?.note ?? null}
        expired={expired}
        onAnalyse={() => {
          setExpired(false);
          setSelected([]);
          analysis.analyse();
        }}
        onRetry={analysis.retry}
      />
    );
  }
  return (
    <>
      {report.note === null ? null : (
        <CAlert color="warning">{report.note}</CAlert>
      )}
      <ReportView
        workspaceId={workspaceId}
        entries={report.entries}
        selected={selected}
        stepNodes={stepNodes}
        readCard={readCard}
        onToggle={(runId) =>
          setSelected((current) => toggleRunSelection(current, runId))
        }
        onSelectionChange={setSelected}
        onConfirm={() => setConfirming(true)}
      />
      <ConfirmDialog
        visible={confirming}
        count={selected.length}
        fromVersion={plan.fromVersion}
        toVersion={plan.toVersion}
        submitting={startBatch.submitting}
        refusal={refusal}
        onCancel={() => setConfirming(false)}
        onConfirm={() => void startBatch.submit(selected)}
      />
    </>
  );
}
