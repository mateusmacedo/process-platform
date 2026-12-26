import type { RunActivation } from '@/shared/api/run-contract';
import { collectionItemText } from '@/shared/process/collection-item';
import {
  compensationName,
  isCompensation,
} from '@/shared/process/compensation';
import { stepInstanceText } from '@/shared/process/step-instance-text';

export interface StepHeadingProps {
  readonly activation: RunActivation;
}

/**
 * O nome da etapa em curso e, embaixo, o que a distingue: o item do "para cada", a instância da etapa que se repete ou,
 * na tarefa de compensação, que ela desfaz uma etapa já concluída do processo cancelado.
 */
export function StepHeading({ activation }: Readonly<StepHeadingProps>) {
  return (
    <>
      <p className="fw-semibold mb-1">
        {isCompensation(activation)
          ? compensationName(activation)
          : activation.stepName}
      </p>
      {isCompensation(activation) ? (
        <p className="text-body-secondary mb-1">
          Compensação: a etapa foi concluída antes do cancelamento e precisa ser
          desfeita.
        </p>
      ) : null}
      {activation.item === undefined ? null : (
        <p className="text-body-secondary mb-1">
          {collectionItemText(activation.item)}
        </p>
      )}
      {activation.repetition === undefined ? null : (
        <p className="text-body-secondary mb-1">
          {stepInstanceText(activation.repetition)}
        </p>
      )}
    </>
  );
}
