'use client';

import { CButton } from '@coreui/react';
import { ErrorState, LoadingState } from '@/shared/ui/states';
import { RevisionCompare } from '../revision-compare';
import type { ProcessSource, ProcessVersions } from '../use-process-versions';

export interface MigrationCompareStepProps {
  readonly source: ProcessSource | null;
  readonly processId: string;
  readonly versions: ProcessVersions;
  readonly onBack: () => void;
  readonly onContinue: () => void;
}

/** A comparação entre as versões do processo, antes de montar o mapa de nós. */
export function MigrationCompareStep(
  props: Readonly<MigrationCompareStepProps>,
) {
  const { source, processId, versions, onBack, onContinue } = props;
  const { reading } = versions;
  if (reading.kind === 'loading') {
    return <LoadingState label="Carregando as versões" />;
  }
  if (reading.kind === 'failed') {
    return <ErrorState message={reading.message} onRetry={versions.retry} />;
  }
  return (
    <div className="d-grid gap-3">
      <RevisionCompare
        source={source}
        processId={processId}
        versions={reading.versions}
      />
      <div className="d-flex gap-2">
        <CButton
          color="secondary"
          variant="outline"
          type="button"
          onClick={onBack}
        >
          Voltar
        </CButton>
        <CButton color="primary" type="button" onClick={onContinue}>
          Continuar
        </CButton>
      </div>
    </div>
  );
}
