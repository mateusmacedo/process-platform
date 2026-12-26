import type { StepInstance } from './step-instance';
import { stepInstanceText } from './step-instance-text';

export interface StepInstanceLineProps {
  /** A instância da etapa que se repete; sem ela, a linha não aparece. */
  readonly instance: StepInstance | undefined;
  /** O id com que outro elemento cita a linha no nome dele. */
  readonly id?: string;
}

/** A linha que diz qual instância é, na tarefa, na etapa aberta e na intervenção. */
export function StepInstanceLine({
  instance,
  id,
}: Readonly<StepInstanceLineProps>) {
  if (instance === undefined) {
    return null;
  }
  return (
    <p id={id} className="small fw-semibold mb-0">
      {stepInstanceText(instance)}
    </p>
  );
}
