import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { BoardLane } from '../model/board';

/** Uma coluna que passa a ser, ou deixa de ser, protegida. */
export interface GuardChoice {
  readonly columnId: string;
  readonly guarded: boolean;
}

export interface BindingGuardFieldsProps {
  /** Todas as colunas, menos a de início, que é onde a pessoa põe o cartão. */
  readonly lanes: readonly BoardLane[];
  readonly guardedColumnIds: readonly string[];
  /** O motivo da recusa de cada coluna protegida, pelo id dela. */
  readonly refusals: Readonly<Record<string, string>>;
  readonly onChange: (choice: GuardChoice) => void;
}

/** Colunas protegidas: o cartão do vínculo só entra nelas levado pelo processo ou por regra do quadro. */
export function BindingGuardFields({
  lanes,
  guardedColumnIds,
  refusals,
  onChange,
}: Readonly<BindingGuardFieldsProps>) {
  const id = useId();
  if (lanes.length === 0) {
    return null;
  }
  const refused = lanes.filter((lane) => Object.hasOwn(refusals, lane.id));
  return (
    <fieldset>
      <legend className="small text-body-secondary mb-1">
        Colunas protegidas: o cartão só entra nelas levado pelo processo ou por
        regra do quadro.
      </legend>
      <div className="d-flex flex-wrap column-gap-3">
        {lanes.map((lane) => (
          <CheckField
            key={lane.id}
            id={`${id}-${lane.id}`}
            label={`Proteger ${lane.title}`}
            checked={guardedColumnIds.includes(lane.id)}
            onChange={(guarded) => onChange({ columnId: lane.id, guarded })}
          />
        ))}
      </div>
      {refused.map((lane) => (
        <p key={lane.id} className="small text-danger mb-0" role="alert">
          {lane.title}: {refusals[lane.id]}
        </p>
      ))}
    </fieldset>
  );
}
