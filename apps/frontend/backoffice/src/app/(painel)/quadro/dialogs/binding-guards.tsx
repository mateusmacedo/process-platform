import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { withGuardedLane } from '../model/binding-guards';
import type { BoardLane, BoardStartBinding } from '../model/board';

export interface BindingGuardsProps {
  readonly binding: BoardStartBinding;
  /** Todas as colunas do quadro; a de entrada do vínculo fica de fora, porque é a pessoa que põe o card nela. */
  readonly lanes: readonly BoardLane[];
  readonly onChange: (binding: BoardStartBinding) => void;
}

/** Colunas protegidas do vínculo: uma caixa por coluna que só o processo ou uma regra do quadro pode preencher. */
export function BindingGuards({
  binding,
  lanes,
  onChange,
}: Readonly<BindingGuardsProps>) {
  const id = useId();
  const guarded = binding.guardedLaneIds ?? [];
  const choices = lanes.filter((lane) => lane.id !== binding.laneId);
  if (choices.length === 0) {
    return null;
  }
  return (
    <fieldset className="ms-3 mt-1">
      <legend className="small text-body-secondary mb-1">
        Colunas protegidas: o card deste vínculo só entra nelas levado pelo
        processo ou por regra do quadro.
      </legend>
      <div className="d-flex flex-wrap column-gap-3">
        {choices.map((lane) => (
          <CheckField
            key={lane.id}
            id={`${id}-${lane.id}`}
            label={`Proteger ${lane.title}`}
            checked={guarded.includes(lane.id)}
            onChange={(checked) =>
              onChange(
                withGuardedLane({ binding, laneId: lane.id, guarded: checked }),
              )
            }
          />
        ))}
      </div>
    </fieldset>
  );
}
