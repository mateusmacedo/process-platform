'use client';

import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import { FileDownloadButton } from './file-download-button';
import { MultilineText } from './multiline-text';
import type { StepDataView } from './process-data';
import type { DataEntry } from './step-marks';

// WHY: cada arquivo já mostra o nome junto do botão dele.
function isOnlyFileNames({ value, files }: DataEntry): boolean {
  return value === files?.map((file) => file.name).join(', ');
}

export interface ProcessDataListProps {
  readonly steps: readonly StepDataView[];
  readonly workspaceId: string;
}

/**
 * O que cada etapa do processo deixou até aqui, na ordem em que deixou: é o que as etapas seguintes leem nas condições
 * e nos valores iniciais. Fica recolhido até a pessoa abrir.
 */
export function ProcessDataList({
  steps,
  workspaceId,
}: Readonly<ProcessDataListProps>) {
  const listId = useId();
  const [expanded, setExpanded] = useState(false);
  if (steps.length === 0) {
    return null;
  }
  const count = steps.length === 1 ? '1 etapa' : `${steps.length} etapas`;
  return (
    <div>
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
                    <dd>
                      {isOnlyFileNames(entry) ? null : (
                        <MultilineText text={entry.value} />
                      )}
                      {entry.files?.map((file) => (
                        <FileDownloadButton
                          key={`${file.taskId}/${file.fileId}`}
                          workspaceId={workspaceId}
                          file={file}
                        />
                      ))}
                      {entry.mark === undefined ? null : (
                        <span className="d-block text-body-secondary">
                          {entry.mark}
                        </span>
                      )}
                    </dd>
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
