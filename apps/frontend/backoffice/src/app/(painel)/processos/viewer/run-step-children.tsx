import { useId } from 'react';

import { runDiagramHref } from '@/shared/process/run-links';
import { PanelLink } from '@/shared/ui/panel-link';

import type { StepChild } from './step-details';

export interface RunStepChildrenProps {
  /** As execuções filhas que a etapa de subprocesso espera. */
  readonly waits: readonly StepChild[];
}

/** A execução filha que a etapa espera: o estado dela, quando lido, e o caminho para abri-la. */
export function RunStepChildren({ waits }: Readonly<RunStepChildrenProps>) {
  const titleId = useId();
  if (waits.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Execução filha
      </h4>
      <ul className="list-unstyled d-grid gap-2 small mb-0">
        {waits.map((child, index) => (
          <li key={child.childRunId ?? index}>
            <p className="mb-1">
              {child.stateText === undefined
                ? 'Espera a execução filha terminar.'
                : `Espera a execução filha terminar. Estado da filha: ${child.stateText}.`}
            </p>
            {child.childRunId === undefined ? null : (
              <PanelLink href={runDiagramHref(child.childRunId)}>
                Abrir a execução filha
              </PanelLink>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
