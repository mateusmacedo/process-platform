import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';
import type { BoardOption } from '../use-card-subjects';
import { NO_TASK_FILTER, type TaskFilter } from './use-task-filter';

export interface TaskFiltersProps {
  readonly filter: TaskFilter;
  /** Os quadros do workspace que a pessoa pode ler. */
  readonly boards: readonly BoardOption[];
  readonly onChange: (filter: TaskFilter) => void;
}

/**
 * Filtro da tela de tarefas: o quadro das tarefas, aplicado pelo serviço. O quadro lembrado que a pessoa não vê mais
 * continua no seletor, para ela poder tirá-lo.
 */
export function TaskFilters({
  filter,
  boards,
  onChange,
}: Readonly<TaskFiltersProps>) {
  const id = useId();
  const known = boards.some((board) => board.id === filter.boardId);
  return (
    <fieldset className="d-flex flex-wrap align-items-end gap-3 mb-3">
      <legend className="visually-hidden">Filtrar as tarefas</legend>
      <CFormSelect
        id={`${id}-board`}
        size="sm"
        label="Quadro"
        value={filter.boardId}
        onChange={(event) => onChange({ boardId: event.target.value })}
      >
        <option value="">Todos os quadros</option>
        {boards.map((board) => (
          <option key={board.id} value={board.id}>
            {board.name}
          </option>
        ))}
        {filter.boardId !== '' && !known ? (
          <option value={filter.boardId}>Quadro escolhido antes</option>
        ) : null}
      </CFormSelect>
      {filter.boardId === '' ? null : (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() => onChange(NO_TASK_FILTER)}
        >
          Limpar filtro
        </CButton>
      )}
    </fieldset>
  );
}
