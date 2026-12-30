import { CButton } from '@coreui/react';
import type { RevisionSummary } from '@/shared/api/process-contract';
import {
  type DirectoryReading,
  useWorkspaceDirectory,
} from '@/shared/process/workspace-directory';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import type { RevisionHistory } from './use-revision-history';

const DATE = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

function authorName(reading: DirectoryReading, id: string): string {
  if (reading.kind !== 'ready') {
    return id;
  }
  const person = reading.directory.people.find((item) => item.id === id);
  return person?.name ?? id;
}

export interface DraftHistoryTableProps {
  readonly history: RevisionHistory;
  readonly canRestore: boolean;
  readonly onCompare: (number: number) => void;
  readonly onRestore: (number: number) => void;
}

export function DraftHistoryTable({
  history,
  canRestore,
  onCompare,
  onRestore,
}: Readonly<DraftHistoryTableProps>) {
  const directory = useWorkspaceDirectory();
  const { items, phase } = history;
  if (phase.kind === 'failed' && items.length === 0) {
    return <ErrorState message={phase.message} onRetry={history.retry} />;
  }
  if (phase.kind === 'loading' && items.length === 0) {
    return <LoadingState label="Carregando o histórico…" />;
  }
  if (items.length === 1 && items[0]?.number === 1) {
    return (
      <EmptyState message="O rascunho só tem a revisão 1: ainda não há o que comparar." />
    );
  }
  const rowProps = { canRestore, onCompare, onRestore };
  return (
    <>
      <table className="table table-sm small align-middle mb-0">
        <thead>
          <tr>
            <th scope="col">Revisão</th>
            <th scope="col">Quando</th>
            <th scope="col">Autor</th>
            <th scope="col">Ações</th>
          </tr>
        </thead>
        <tbody>
          {items.map((revision, index) => (
            <HistoryRow
              key={revision.id}
              revision={revision}
              current={index === 0}
              author={authorName(directory, revision.author)}
              {...rowProps}
            />
          ))}
        </tbody>
      </table>
      {history.moreFailure === undefined ? null : (
        <p role="alert" className="small text-danger mb-0">
          {history.moreFailure}
        </p>
      )}
      {history.hasMore ? (
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          disabled={history.loadingMore}
          onClick={history.loadMore}
        >
          Carregar mais
        </CButton>
      ) : null}
    </>
  );
}

interface HistoryRowProps extends Omit<DraftHistoryTableProps, 'history'> {
  readonly revision: RevisionSummary;
  readonly current: boolean;
  readonly author: string;
}

function HistoryRow({
  revision,
  current,
  author,
  canRestore,
  onCompare,
  onRestore,
}: Readonly<HistoryRowProps>) {
  const { number, at, restoredFrom } = revision;
  return (
    <tr>
      <th scope="row">
        {number}
        {current ? <span className="badge bg-info ms-2">atual</span> : null}
        {restoredFrom === undefined ? null : (
          <span className="d-block fw-normal text-body-secondary">
            voltada da revisão {restoredFrom}
          </span>
        )}
      </th>
      <td>{DATE.format(new Date(at))}</td>
      <td>{author}</td>
      <td>
        {current ? null : (
          <CButton
            color="secondary"
            variant="outline"
            size="sm"
            type="button"
            className="me-2"
            aria-label={`Comparar com a atual: revisão ${number}`}
            onClick={() => onCompare(number)}
          >
            Comparar com a atual
          </CButton>
        )}
        {canRestore ? (
          <CButton
            color="primary"
            variant="outline"
            size="sm"
            type="button"
            disabled={current}
            onClick={() => onRestore(number)}
          >
            Voltar à revisão {number}
          </CButton>
        ) : null}
      </td>
    </tr>
  );
}
