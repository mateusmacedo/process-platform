import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import type { StepDataView } from './run-data-view';

export interface RunDataListProps {
  readonly steps: readonly StepDataView[];
  /** A lista já aparece aberta, como na execução encerrada. */
  readonly open?: boolean;
}

/**
 * O que cada etapa do processo produziu até aqui, na ordem do roteiro: é o que as etapas seguintes leem nas
 * condições e nos valores iniciais. Fica recolhido enquanto o processo anda, como a trilha.
 */
export function RunDataList({
  steps,
  open = false,
}: Readonly<RunDataListProps>) {
  const listId = useId();
  const [expanded, setExpanded] = useState(open);
  if (steps.length === 0) {
    return null;
  }
  const count = steps.length === 1 ? '1 etapa' : `${steps.length} etapas`;
  return (
    <div className="kanban-process__data">
      <CButton
        type="button"
        color="link"
        size="sm"
        className="p-0"
        aria-expanded={expanded}
        aria-controls={listId}
        onClick={() => setExpanded((current) => !current)}
      >
        Dados do processo ({count})
      </CButton>
      {expanded ? (
        <ul
          id={listId}
          aria-label="Dados do processo"
          className="list-unstyled d-grid gap-2 mt-2 mb-0 small"
        >
          {steps.map((step) => (
            <li key={step.stepRef}>
              <span className="fw-semibold">{step.name}</span>
              <dl className="kanban-process__facts mb-0">
                {step.entries.map((entry) => (
                  <div key={entry.label}>
                    <dt>{entry.label}</dt>
                    <dd>{entry.value}</dd>
                  </div>
                ))}
              </dl>
            </li>
          ))}
        </ul>
      ) : null}
    </div>
  );
}
