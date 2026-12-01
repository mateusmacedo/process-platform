import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { BoardLane } from '../model/board';

export interface LimitLanesFieldProps {
  readonly lanes: readonly BoardLane[];
  readonly doneLaneId: string;
  /** Colunas marcadas como "usa limite". */
  readonly laneIds: readonly string[];
  readonly onChange: (laneIds: readonly string[]) => void;
}

/** Quais colunas usam limite de cards; a de conclusão aparece desmarcada e sem escolha. */
export function LimitLanesField({
  lanes,
  doneLaneId,
  laneIds,
  onChange,
}: Readonly<LimitLanesFieldProps>) {
  const id = useId();

  function toggle(laneId: string) {
    const next = laneIds.includes(laneId)
      ? laneIds.filter((candidate) => candidate !== laneId)
      : [...laneIds, laneId];
    onChange(next);
  }

  return (
    <fieldset>
      <legend className="fs-6 fw-semibold">Limite de cards</legend>
      <p className="small text-body-secondary mb-2">
        Marque as colunas de trabalho que têm limite. Só nelas o menu da coluna
        oferece "Limite de cards"; desmarcar tira o limite e o bloqueio.
      </p>
      <div className="d-grid gap-1">
        {lanes.map((lane) => {
          const isDone = lane.id === doneLaneId;
          return (
            <CheckField
              key={lane.id}
              id={`${id}-${lane.id}`}
              label={
                isDone
                  ? `${lane.title} (a coluna de conclusão não usa limite)`
                  : lane.title
              }
              checked={!isDone && laneIds.includes(lane.id)}
              disabled={isDone}
              onChange={() => toggle(lane.id)}
            />
          );
        })}
      </div>
    </fieldset>
  );
}
