import type { TaskData, TaskField } from '@/shared/api/task-contract';

import { fieldSourcesOf } from './field-source';
import { useFieldCard } from './use-field-card';
import { useTaskProcessData } from './use-task-process-data';

export interface FieldSourcesProps {
  readonly workspaceId: string;
  readonly task: TaskData;
  readonly field: TaskField;
  readonly instruction: string;
  readonly excerpts: readonly string[];
}

/** Os trechos usados na sugestão, cada um com onde foi encontrado, depois de lidos o cartão e os dados do processo. */
export function FieldSources({
  workspaceId,
  task,
  field,
  instruction,
  excerpts,
}: Readonly<FieldSourcesProps>) {
  const processData = useTaskProcessData({ task, workspaceId });
  const { settled, card } = useFieldCard({ workspaceId, cardId: task.cardId });
  const located = settled && processData.kind !== 'loading';
  const read = {
    ...task,
    processData:
      processData.kind === 'ready' ? processData.data : task.processData,
  };
  const sourcesOf = (excerpt: string) =>
    fieldSourcesOf({
      excerpt,
      task: read,
      card,
      fieldLabel: field.label,
      instruction,
    });
  return (
    <>
      {excerpts.map((excerpt) => (
        <div key={excerpt} className="small text-body-secondary">
          <p className="mb-0">Trecho usado: “{excerpt}”</p>
          {located ? (
            <ul className="list-inline mb-0">
              {sourcesOf(excerpt).map((source) => (
                <li key={source} className="list-inline-item fw-semibold">
                  {source}
                </li>
              ))}
            </ul>
          ) : null}
        </div>
      ))}
    </>
  );
}
