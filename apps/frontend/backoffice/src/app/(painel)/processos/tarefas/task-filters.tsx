import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  NO_TASK_FILTER,
  type TaskFilter,
  UNASSIGNED,
} from '@/shared/process/board-tasks';
import { CheckField } from '@/shared/ui/check-field';

export interface TaskFiltersProps {
  readonly filter: TaskFilter;
  /** Papéis que aparecem nas tarefas. */
  readonly roles: readonly string[];
  /** Responsáveis que aparecem nas tarefas. */
  readonly assignees: readonly string[];
  readonly onChange: (patch: Partial<TaskFilter>) => void;
}

/** Filtros da caixa de tarefas: papel da etapa, responsável pelo card e só as atrasadas. */
export function TaskFilters({
  filter,
  roles,
  assignees,
  onChange,
}: Readonly<TaskFiltersProps>) {
  const id = useId();
  const filtering =
    filter.role !== '' || filter.assignee !== '' || filter.overdueOnly;
  return (
    <fieldset className="d-flex flex-wrap align-items-end gap-3 mb-3">
      <legend className="visually-hidden">Filtrar as tarefas</legend>
      <CFormSelect
        id={`${id}-role`}
        size="sm"
        label="Papel"
        value={filter.role}
        onChange={(event) => onChange({ role: event.target.value })}
      >
        <option value="">Todos os papéis</option>
        {roles.map((role) => (
          <option key={role} value={role}>
            {role}
          </option>
        ))}
      </CFormSelect>
      <CFormSelect
        id={`${id}-assignee`}
        size="sm"
        label="Responsável"
        value={filter.assignee}
        onChange={(event) => onChange({ assignee: event.target.value })}
      >
        <option value="">Todos os responsáveis</option>
        <option value={UNASSIGNED}>Sem responsável</option>
        {assignees.map((assignee) => (
          <option key={assignee} value={assignee}>
            {assignee}
          </option>
        ))}
      </CFormSelect>
      <CheckField
        id={`${id}-overdue`}
        label="Só atrasadas"
        checked={filter.overdueOnly}
        onChange={(overdueOnly) => onChange({ overdueOnly })}
      />
      {filtering ? (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() => onChange(NO_TASK_FILTER)}
        >
          Limpar filtros
        </CButton>
      ) : null}
    </fieldset>
  );
}
