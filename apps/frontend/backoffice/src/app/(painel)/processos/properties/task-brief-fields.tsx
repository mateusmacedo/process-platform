import { FIELD_LABEL } from '../model/conversion';
import { blockIssue } from './block-issue';
import type { FieldProps } from './field-controls';
import { TaskPriorityField } from './task-priority-field';
import { TaskSubjectField } from './task-subject-field';

/** O assunto com que a tarefa do bloco chega a quem a recebe. */
export function SubjectField({ node, issues, update }: Readonly<FieldProps>) {
  return (
    <TaskSubjectField
      label={FIELD_LABEL.subject}
      value={node.data.subject}
      issue={blockIssue({
        issues,
        code: 'subject-expression',
        nodeId: node.id,
      })}
      onChange={(subject) => update({ subject })}
    />
  );
}

/** A prioridade com que a tarefa do bloco nasce. */
export function PriorityField({ node, issues, update }: Readonly<FieldProps>) {
  return (
    <TaskPriorityField
      label={FIELD_LABEL.priority}
      value={node.data.priority}
      issue={blockIssue({
        issues,
        code: 'priority-expression',
        nodeId: node.id,
      })}
      onChange={(priority) => update({ priority })}
    />
  );
}
