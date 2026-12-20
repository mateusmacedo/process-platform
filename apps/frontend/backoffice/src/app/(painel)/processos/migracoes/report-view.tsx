import { CAlert, CButton } from '@coreui/react';
import { useMemo, useState } from 'react';
import type { MigrationEntry } from '@/shared/api/migration-contract';
import { MIGRATION_BATCH_LIMIT } from '@/shared/api/migration-contract';
import { ReportPager } from './report-pager';
import {
  entriesOfPage,
  exceedsBatchLimit,
  migratableRunIds,
  reportPageCount,
  runsLabel,
} from './report-selection';
import { ReportTable } from './report-table';
import { type CardTitleReader, useCardTitles } from './use-card-titles';
import type { NodeOption } from './version-nodes';

export interface ReportViewProps {
  readonly workspaceId: string;
  readonly entries: readonly MigrationEntry[];
  readonly selected: readonly string[];
  readonly stepNodes: readonly NodeOption[];
  readonly readCard: CardTitleReader;
  readonly onToggle: (runId: string) => void;
  readonly onSelectionChange: (runIds: readonly string[]) => void;
  readonly onConfirm: () => void;
}

const EMPTY_TEXT = 'Nenhuma execução em curso nesta versão.';

/** O relatório da análise: contador do lote, seleção e a tabela das execuções, uma página por vez. */
export function ReportView(props: ReportViewProps) {
  const {
    workspaceId,
    entries,
    selected,
    stepNodes,
    readCard,
    onToggle,
    onSelectionChange,
    onConfirm,
  } = props;
  const [requestedPage, setRequestedPage] = useState(0);
  const pageCount = reportPageCount(entries.length);
  const page = Math.min(requestedPage, pageCount - 1);
  const visible = useMemo(() => entriesOfPage(entries, page), [entries, page]);
  const cardIds = useMemo(
    () =>
      visible.flatMap((entry) => (entry.cardId === null ? [] : [entry.cardId])),
    [visible],
  );
  const cardLabels = useCardTitles({ workspaceId, cardIds, read: readCard });

  if (entries.length === 0) {
    return <p>{EMPTY_TEXT}</p>;
  }
  const overLimit = exceedsBatchLimit(selected.length);
  const migratable = migratableRunIds(entries);
  return (
    <div>
      <p>
        {selected.length} de {MIGRATION_BATCH_LIMIT} execuções selecionadas
      </p>
      {overLimit ? (
        <CAlert color="danger">
          Um lote aceita no máximo {MIGRATION_BATCH_LIMIT} execuções. Desmarque
          algumas para continuar.
        </CAlert>
      ) : null}
      <div>
        <CButton
          color="secondary"
          variant="outline"
          onClick={() => onSelectionChange(migratable)}
        >
          Marcar todas
        </CButton>{' '}
        <CButton
          color="secondary"
          variant="outline"
          onClick={() => onSelectionChange([])}
        >
          Limpar
        </CButton>{' '}
        <CButton
          color="primary"
          disabled={selected.length === 0 || overLimit}
          onClick={onConfirm}
        >
          Continuar com {runsLabel(selected.length)}
        </CButton>
      </div>
      <ReportTable
        entries={visible}
        selected={selected}
        stepNodes={stepNodes}
        cardLabels={cardLabels}
        onToggle={onToggle}
      />
      <ReportPager
        page={page}
        pageCount={pageCount}
        onPage={setRequestedPage}
      />
    </div>
  );
}
