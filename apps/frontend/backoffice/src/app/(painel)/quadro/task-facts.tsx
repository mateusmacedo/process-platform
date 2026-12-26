import type { TaskData } from '@/shared/api/task-contract';
import { NoCandidateBadge } from '@/shared/process/no-candidate-badge';
import { candidatesText } from '@/shared/process/task-candidates-text';
import {
  claimText,
  dueText,
  isOverdue,
  type TaskViewer,
} from '@/shared/process/task-handling';
import type { WorkspaceDirectory } from '@/shared/process/workspace-directory';

export interface TaskFactsProps {
  readonly task: TaskData;
  readonly viewer: TaskViewer;
  /** As pessoas, os papéis e os agrupamentos do espaço, para os nomes; `null` enquanto não foram lidos. */
  readonly directory: WorkspaceDirectory | null;
  /** A hora de referência do prazo. */
  readonly now: Date;
}

/** Quem responde pela tarefa, com quem ela está e o prazo, numa linha curta, com o selo da tarefa vencida. */
export function TaskFacts({
  task,
  viewer,
  directory,
  now,
}: Readonly<TaskFactsProps>) {
  const { candidates } = task;
  const responds = candidatesText({ candidates, directory, viewer });
  const holder = claimText({ claim: task.claim, directory, viewer });
  return (
    <span className="d-block small text-body-secondary">
      {`Responde: ${responds} · Com: ${holder} · Prazo: ${dueText({ task, now })}`}
      <NoCandidateBadge candidates={candidates} />
      {isOverdue({ task, now }) ? (
        <span className="badge text-bg-danger ms-2">Vencida</span>
      ) : null}
    </span>
  );
}
