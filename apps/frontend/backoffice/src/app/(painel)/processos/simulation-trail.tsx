import { useId } from 'react';
import type { SimulationEffect } from '@/shared/api/process-simulation-contract';
import { MultilineText } from '@/shared/process/multiline-text';
import type { Declarations } from './model/declarations';
import { trailLines } from './simulation-trail-text';

export interface SimulationTrailProps {
  readonly trail: readonly SimulationEffect[];
  readonly declarations: Declarations;
}

/** O que a simulação fez até aqui, em ordem: decisões com a condição que as escolheu, tarefas, marcos e o fim. */
export function SimulationTrail({
  trail,
  declarations,
}: Readonly<SimulationTrailProps>) {
  const titleId = useId();
  return (
    <div className="d-grid gap-1">
      <h3 id={titleId} className="h6 mb-0">
        Trilha
      </h3>
      <ol aria-labelledby={titleId} className="small ps-3 mb-0 d-grid gap-1">
        {trailLines({ trail, declarations }).map((line) => (
          <li key={line.key}>
            {line.text}
            {line.details.length > 0 ? (
              <ul className="list-unstyled mb-0 text-body-secondary">
                {line.details.map((detail) => (
                  <li key={detail}>
                    <MultilineText text={detail} />
                  </li>
                ))}
              </ul>
            ) : null}
          </li>
        ))}
      </ol>
    </div>
  );
}
