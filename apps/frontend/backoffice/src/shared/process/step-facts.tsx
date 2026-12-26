import { FileDownloadButton } from './file-download-button';
import { MultilineText } from './multiline-text';
import type { DataEntry } from './step-marks';

/** Um dado da etapa; o `id` distingue dois campos com o mesmo rótulo. */
export interface StepFact extends DataEntry {
  readonly id?: string;
}

// WHY: cada arquivo já mostra o nome junto do botão dele.
function isOnlyFileNames({ value, files }: DataEntry): boolean {
  return value === files?.map((file) => file.name).join(', ');
}

export interface StepFactsProps {
  readonly entries: readonly StepFact[];
  readonly workspaceId: string;
}

/** Os dados que uma etapa deixou, cada um com o rótulo, o valor, os arquivos para baixar e o aviso dele. */
export function StepFacts({ entries, workspaceId }: Readonly<StepFactsProps>) {
  return (
    <dl className="kanban-process__facts mb-0">
      {entries.map((entry) => (
        <div key={entry.id ?? entry.label}>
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
              <span className="d-block text-body-secondary">{entry.mark}</span>
            )}
          </dd>
        </div>
      ))}
    </dl>
  );
}
