import type { RunActivation, RunData } from '@/shared/api/run-contract';
import { PanelLink } from '@/shared/ui/panel-link';

import { runDiagramHref } from './run-links';

/** A execução filha que uma etapa da mãe espera terminar, com o endereço para abri-la. */
export interface ChildLink {
  readonly runId: string;
  readonly stepName: string;
}

/** As etapas da execução que esperam uma execução filha terminar. */
export function childActivations(run: RunData): RunActivation[] {
  return run.activations.filter((item) => item.waiting === 'child');
}

/** As filhas que a execução espera e que o serviço identificou; a etapa sem `childRunId` fica fora. */
export function childLinksOf(run: RunData): ChildLink[] {
  const links: ChildLink[] = [];
  for (const activation of childActivations(run)) {
    if (activation.childRunId !== undefined) {
      links.push({
        runId: activation.childRunId,
        stepName: activation.stepName,
      });
    }
  }
  return links;
}

export interface ChildLinkAnchorProps {
  readonly child: ChildLink;
  /** Com mais de uma filha, o texto diz de qual etapa é cada uma. */
  readonly several: boolean;
  readonly className?: string;
}

/** O link "Abrir a execução filha", que leva ao diagrama dela. */
export function ChildLinkAnchor({
  child,
  several,
  className,
}: Readonly<ChildLinkAnchorProps>) {
  const text = several
    ? `Abrir a execução filha de "${child.stepName}"`
    : 'Abrir a execução filha';
  return (
    <PanelLink href={runDiagramHref(child.runId)} className={className}>
      {text}
    </PanelLink>
  );
}

export interface ChildWaitFactsProps {
  readonly activation: RunActivation;
  readonly className?: string;
}

/** O que a etapa espera da execução filha e o caminho até ela, quando o serviço a identificou. */
export function ChildWaitFacts({
  activation,
  className,
}: Readonly<ChildWaitFactsProps>) {
  return (
    <p className={className}>
      Espera a execução filha terminar.
      {activation.childRunId === undefined ? null : (
        <>
          {' '}
          <ChildLinkAnchor
            child={{
              runId: activation.childRunId,
              stepName: activation.stepName,
            }}
            several={false}
          />
        </>
      )}
    </p>
  );
}
