import { TASK_PRIORITIES } from '@/shared/api/task-attributes-contract';
import { priorityText } from '@/shared/process/task-attributes-text';

/** As opções de uma lista de prioridades, da mais alta à mais baixa. */
export function PriorityOptions() {
  return TASK_PRIORITIES.map((priority) => (
    <option key={priority} value={priority}>
      {priorityText(priority)}
    </option>
  ));
}
