import {
  CAlert,
  CButton,
  CTable,
  CTableBody,
  CTableDataCell,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from '@coreui/react';
import type { MigrationApi } from '@/shared/api/migration-api';
import { migrationBlockText } from '@/shared/api/migration-block-texts';
import type {
  MigrationBatch,
  MigrationBatchItem,
} from '@/shared/api/migration-contract';
import { PanelLink } from '@/shared/ui/panel-link';
import { migrationErrorText } from './analysis-step-messages';
import { batchItemStatusText } from './batch-status-text';
import { useBatch } from './batch-use-batch';

export interface BatchProgressProps {
  readonly workspaceId: string;
  readonly api: MigrationApi;
  readonly initial: MigrationBatch;
}

/** O acompanhamento do lote: estado de cada item, cancelamento e o relatório final. */
export function BatchProgress(props: BatchProgressProps) {
  const { workspaceId, api, initial } = props;
  const state = useBatch({ workspaceId, api, initial });
  const { batch, error } = state;
  const hasPending = batch.report.pending > 0;
  return (
    <div>
      <BatchReport batch={batch} />
      {error === null ? null : (
        <CAlert color="danger">
          <p>{migrationErrorText(error)}</p>
          <CButton color="primary" onClick={state.retry}>
            Tentar de novo
          </CButton>
        </CAlert>
      )}
      <CButton
        color="secondary"
        variant="outline"
        disabled={!hasPending || state.cancelling}
        onClick={() => void state.cancel()}
      >
        Cancelar os que não começaram
      </CButton>
      <CTable>
        <CTableHead>
          <CTableRow>
            <CTableHeaderCell scope="col">Execução</CTableHeaderCell>
            <CTableHeaderCell scope="col">Execução nova</CTableHeaderCell>
            <CTableHeaderCell scope="col">Situação</CTableHeaderCell>
            <CTableHeaderCell scope="col">Motivo</CTableHeaderCell>
          </CTableRow>
        </CTableHead>
        <CTableBody>
          {batch.items.map((item) => (
            <BatchItemRow key={item.runId} item={item} />
          ))}
        </CTableBody>
      </CTable>
    </div>
  );
}

interface BatchReportProps {
  readonly batch: MigrationBatch;
}

function BatchReport(props: BatchReportProps) {
  const { report } = props.batch;
  const finished = report.pending === 0 && report.inProgress === 0;
  return (
    <div>
      <p>
        {finished ? 'Relatório final: ' : 'Em andamento: '}
        {report.done} migradas, {report.failed} falhas, {report.cancelled}{' '}
        canceladas, {report.pending} em fila, {report.inProgress} em curso.
      </p>
    </div>
  );
}

interface BatchItemRowProps {
  readonly item: MigrationBatchItem;
}

/** O link leva à execução antiga; o da execução nova aparece quando o item já migrou. */
function BatchItemRow(props: BatchItemRowProps) {
  const { item } = props;
  return (
    <CTableRow>
      <CTableDataCell>
        <PanelLink
          href={`/processos/execucao?run=${encodeURIComponent(item.runId)}`}
        >
          {item.runId}
        </PanelLink>
      </CTableDataCell>
      <CTableDataCell>
        {item.newRunId === null ? (
          '—'
        ) : (
          <PanelLink
            href={`/processos/execucao?run=${encodeURIComponent(item.newRunId)}`}
          >
            {item.newRunId}
          </PanelLink>
        )}
      </CTableDataCell>
      <CTableDataCell>{batchItemStatusText(item.status)}</CTableDataCell>
      <CTableDataCell>
        {item.reason === null ? '' : migrationBlockText(item.reason)}
      </CTableDataCell>
    </CTableRow>
  );
}
