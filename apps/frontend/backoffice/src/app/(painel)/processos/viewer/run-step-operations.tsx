import { useId } from 'react';

import type { StepOperation } from './step-operations';

export interface RunStepOperationsProps {
  /** As operações que valem no bloco, na versão em que a execução roda. */
  readonly operations: readonly StepOperation[];
}

/** A operação de serviço que vale no bloco e se alguém a escolheu ou se ela vem da atividade ou da mensagem. */
export function RunStepOperations({
  operations,
}: Readonly<RunStepOperationsProps>) {
  const titleId = useId();
  if (operations.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Operação do serviço
      </h4>
      <ul className="list-unstyled small mb-0">
        {operations.map(({ key, label, message, chosen, transport }) => (
          <li key={key}>
            {message === undefined ? null : `Mensagem "${message}": `}
            {label}
            <span className="text-body-secondary">
              {chosen ? ' (escolhida no desenho)' : ' (sem escolha no desenho)'}
            </span>
            {transport === undefined ? null : (
              <span className="d-block text-body-secondary text-break">
                {`Transporte: ${transport}`}
              </span>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
