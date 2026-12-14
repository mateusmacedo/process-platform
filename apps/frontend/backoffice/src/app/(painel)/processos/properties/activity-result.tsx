import type { ActivityType } from '@/shared/api/activity-type-contract';

import { propertyTypeLabel } from '../activity-choices';
import { stepKeys } from '../model/data-catalog';
import { STEPS_ROOT } from '../model/expression-roots';
import type { ProcessGraph, ProcessNode } from '../process-graph';

export const RESULT_LEGEND = 'Campos do resultado';

export interface ActivityResultProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly activity: ActivityType;
}

/** Os campos que a atividade devolve, só para leitura, com o caminho pelo qual os blocos seguintes os leem. */
export function ActivityResult({
  node,
  graph,
  activity,
}: Readonly<ActivityResultProps>) {
  const stepKey = stepKeys(graph).get(node.id) ?? '';
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">{RESULT_LEGEND}</legend>
      {activity.output.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          A atividade não devolve campos.
        </p>
      ) : (
        <ul className="list-unstyled small mb-0">
          {activity.output.map((property) => (
            <li key={property.name}>
              <span className="fw-semibold">{property.title}</span>
              {` · ${propertyTypeLabel(property)} · `}
              <code>{`${STEPS_ROOT}.${stepKey}.${property.name}`}</code>
            </li>
          ))}
        </ul>
      )}
    </fieldset>
  );
}
