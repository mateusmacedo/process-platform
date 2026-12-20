import { CAlert, CButton, CSpinner } from '@coreui/react';
import type { ApiError } from '@/shared/api/api-result';
import { isForbidden, migrationErrorText } from './analysis-step-messages';
import type { AnalysisPhase } from './analysis-step-use-analysis';

const ANALYSIS_FAILED_TEXT =
  'A análise falhou e o servidor não informou o motivo. Analise de novo.';

export interface AnalysisStepPanelProps {
  readonly phase: AnalysisPhase;
  readonly error: ApiError | null;
  /** O motivo que o `run` deu para a análise ter falhado; `null` quando não deu. */
  readonly failureNote: string | null;
  readonly expired: boolean;
  readonly onAnalyse: () => void;
  readonly onRetry: () => void;
}

/** Os estados da etapa antes do relatório: começar, esperar, falhar, expirar e acesso negado. */
export function AnalysisStepPanel(props: AnalysisStepPanelProps) {
  const { phase, error, failureNote, expired, onAnalyse, onRetry } = props;
  if (expired) {
    return (
      <CAlert color="warning">
        <p>
          A análise ficou vencida: o plano ou as execuções mudaram depois dela.
        </p>
        <CButton color="primary" onClick={onAnalyse}>
          Reanalisar
        </CButton>
      </CAlert>
    );
  }
  if (phase === 'requesting' || phase === 'polling') {
    return (
      <div>
        <CSpinner size="sm" /> Analisando as execuções em curso…
      </div>
    );
  }
  if (phase === 'analysis-failed') {
    return (
      <CAlert color="danger">
        <p>{failureNote ?? ANALYSIS_FAILED_TEXT}</p>
        <CButton color="primary" onClick={onAnalyse}>
          Analisar de novo
        </CButton>
      </CAlert>
    );
  }
  if (phase === 'timed-out') {
    return (
      <CAlert color="warning">
        <p>A análise demorou demais. Tente de novo.</p>
        <CButton color="primary" onClick={onRetry}>
          Tentar de novo
        </CButton>
      </CAlert>
    );
  }
  if (phase === 'failed' && error !== null) {
    return (
      <CAlert color="danger">
        <p>{migrationErrorText(error)}</p>
        {isForbidden(error) ? null : (
          <CButton color="primary" onClick={onRetry}>
            Tentar de novo
          </CButton>
        )}
      </CAlert>
    );
  }
  return (
    <CButton color="primary" onClick={onAnalyse}>
      Analisar execuções em curso
    </CButton>
  );
}
