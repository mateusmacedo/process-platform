import { useId } from 'react';

import { ProcessMoment } from '@/shared/process/process-moment';

/**
 * WHY: a execução não diz por que entregou a espera a uma pessoa. São dois os motivos: o tempo que não pôde ser
 * calculado e a versão publicada antes de o motor esperar sozinho.
 */
const WITH_PERSON =
  'Esta espera ficou com uma pessoa: não deu para calcular o tempo dela, ou a versão do processo é antiga. A execução segue quando a pessoa concluir a etapa.';

export interface RunStepTimersProps {
  /** Os vencimentos (ISO 8601) dos temporizadores em curso na etapa. */
  readonly dueAts: readonly string[];
  /** A etapa que esperaria um tempo está com uma pessoa. */
  readonly withPerson?: boolean;
}

/**
 * O vencimento do temporizador em curso na etapa, para a pessoa saber quando a execução segue sozinha, ou o aviso de que
 * ela não segue sozinha.
 */
export function RunStepTimers({
  dueAts,
  withPerson = false,
}: Readonly<RunStepTimersProps>) {
  const titleId = useId();
  if (dueAts.length === 0 && !withPerson) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Temporizador
      </h4>
      {withPerson ? (
        <p className="small text-warning-emphasis mb-0">{WITH_PERSON}</p>
      ) : null}
      {dueAts.length === 0 ? null : (
        <ul className="list-unstyled small mb-0">
          {dueAts.map((at) => (
            <li key={at}>
              Vence em <ProcessMoment at={at} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
