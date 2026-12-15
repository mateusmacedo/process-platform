import { CButton } from '@coreui/react';

import type { TimelineEntry } from '@/shared/api/run-contract';
import { ProcessMoment } from '@/shared/process/process-moment';
import { timelineText } from '@/shared/process/timeline-text';

export interface ProcessTimelineProps {
  /** Do fato mais recente ao mais antigo. */
  readonly entries: readonly TimelineEntry[];
  readonly hasMore: boolean;
  readonly onLoadMore: () => void;
}

/** A linha do tempo da execução, do fato mais recente ao mais antigo, com a página seguinte quando a pessoa pede. */
export function ProcessTimeline({
  entries,
  hasMore,
  onLoadMore,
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
            {timelineText(entry)}
          </li>
        ))}
      </ol>
      {hasMore ? (
        <CButton size="sm" color="link" className="px-0" onClick={onLoadMore}>
          Ver registros mais antigos
        </CButton>
      ) : null}
    </details>
  );
}
