import { CButton } from '@coreui/react';

import type { TimelineEntry } from '@/shared/api/run-contract';
import { ProcessMoment } from '@/shared/process/process-moment';
import { timelineText } from '@/shared/process/timeline-text';

export interface ProcessTimelineProps {
  /** Do fato mais recente ao mais antigo. */
  readonly entries: readonly TimelineEntry[];
  readonly hasMore: boolean;
  readonly onLoadMore: () => void;
  /** Lendo a página seguinte. */
  readonly loadingMore?: boolean;
  /** O motivo da falha ao ler a página seguinte; com ele, a tela oferece a nova tentativa. */
  readonly error?: string | null;
  /** O texto do fato na tela que sabe mais do que ele traz, como a que tem o desenho; sem ele, o texto comum. */
  readonly textOf?: (entry: TimelineEntry) => string;
}

/**
 * A linha do tempo da execução, do fato mais recente ao mais antigo, com a página seguinte quando a pessoa pede. A
 * falha ao ler a página seguinte aparece com a nova tentativa, e o que já foi lido continua na tela.
 */
export function ProcessTimeline({
  entries,
  hasMore,
  onLoadMore,
  loadingMore = false,
  error = null,
  textOf = timelineText,
}: Readonly<ProcessTimelineProps>) {
  if (entries.length === 0) {
    return null;
  }
  return (
    <details className="small">
      <summary>Linha do tempo</summary>
      <ol className="list-unstyled mt-2 mb-0 d-grid gap-1">
        {entries.map((entry) => (
          <li key={entry.eventId}>
            <ProcessMoment
              at={entry.occurredAt}
              className="text-body-secondary me-2"
            />
            {textOf(entry)}
          </li>
        ))}
      </ol>
      {error === null ? null : (
        <p role="alert" className="text-danger mb-0 mt-1">
          {error}
        </p>
      )}
      {hasMore ? (
        <CButton
          size="sm"
          color="link"
          className="px-0"
          disabled={loadingMore}
          onClick={onLoadMore}
        >
          {loadMoreLabel({ loadingMore, failed: error !== null })}
        </CButton>
      ) : null}
    </details>
  );
}

interface LoadMoreLabelParams {
  readonly loadingMore: boolean;
  readonly failed: boolean;
}

function loadMoreLabel({ loadingMore, failed }: LoadMoreLabelParams): string {
  if (loadingMore) {
    return 'Carregando…';
  }
  return failed ? 'Tentar de novo' : 'Ver registros mais antigos';
}
