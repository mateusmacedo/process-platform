import type { StepInstance } from './step-instance';

interface RaisableException {
  readonly interrupting: boolean;
}

export interface InstancesLeaveNoteProps {
  /** A instância que a pessoa responde; sem ela, a etapa não se repete e o aviso não aparece. */
  readonly instance: StepInstance | undefined;
  /** As exceções que a pessoa pode acionar na instância. */
  readonly exceptions: readonly RaisableException[];
}

/** O aviso de que a exceção que interrompe a etapa vale para o conjunto, e não só para a instância de quem a aciona. */
export function InstancesLeaveNote({
  instance,
  exceptions,
}: Readonly<InstancesLeaveNoteProps>) {
  const interrupts = exceptions.some((exception) => exception.interrupting);
  if (instance === undefined || !interrupts) {
    return null;
  }
  return (
    <p className="small text-body-secondary mb-0">
      A etapa se repete: a exceção que a interrompe encerra todas as instâncias,
      e não só esta.
    </p>
  );
}
