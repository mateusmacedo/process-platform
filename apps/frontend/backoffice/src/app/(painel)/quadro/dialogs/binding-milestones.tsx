import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { BoardLane, BoardStartBinding } from '../model/board';
import {
  bindingMilestones,
  milestoneLaneId,
  withMilestoneLane,
} from '../model/milestones';

export interface BindingMilestonesProps {
  readonly binding: BoardStartBinding;
  /** Todas as colunas do quadro: o marco pode levar o card a qualquer uma, inclusive a de conclusão. */
  readonly lanes: readonly BoardLane[];
  readonly onChange: (binding: BoardStartBinding) => void;
}

/** Coluna de destino de cada marco da versão vinculada; processo sem marco não mostra nada. */
export function BindingMilestones({
  binding,
  lanes,
  onChange,
}: Readonly<BindingMilestonesProps>) {
  const id = useId();
  const milestones = bindingMilestones(binding);
  if (milestones.length === 0) {
    return null;
  }
  return (
    <fieldset className="ms-3 mt-1">
      <legend className="small text-body-secondary mb-1">
        Quando a execução chega a um marco, o card vai para a coluna escolhida.
      </legend>
      <div className="d-grid gap-1">
        {milestones.map((milestone, index) => (
          <CFormSelect
            key={milestone}
            id={`${id}-${index}`}
            size="sm"
            label={`Marco ${milestone}: coluna de destino`}
            value={milestoneLaneId({ binding, milestone }) ?? ''}
            onChange={(event) =>
              onChange(
                withMilestoneLane({
                  binding,
                  milestone,
                  laneId: event.target.value,
                }),
              )
            }
          >
            <option value="">Não mover o card</option>
            {lanes.map((lane) => (
              <option key={lane.id} value={lane.id}>
                {lane.title}
              </option>
            ))}
          </CFormSelect>
        ))}
      </div>
    </fieldset>
  );
}
