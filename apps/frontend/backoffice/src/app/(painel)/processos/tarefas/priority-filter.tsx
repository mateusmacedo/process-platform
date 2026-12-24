import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { PriorityOptions } from './priority-options';

const ALL = '';

export interface PriorityFilterProps {
  /** A prioridade escolhida; `null` com todas. */
  readonly priority: number | null;
  readonly onChange: (priority: number | null) => void;
}

/** O filtro da caixa pela prioridade: todas ou uma delas. */
export function PriorityFilter({
  priority,
  onChange,
}: Readonly<PriorityFilterProps>) {
  const id = useId();
  return (
    <div className="col-sm-6 col-lg-3 mb-2">
      <CFormSelect
        id={id}
        size="sm"
        label="Filtrar por prioridade"
        value={priority ?? ALL}
        onChange={(event) => {
          const { value } = event.target;
          onChange(value === ALL ? null : Number(value));
        }}
      >
        <option value={ALL}>Todas</option>
        <PriorityOptions />
      </CFormSelect>
    </div>
  );
}
