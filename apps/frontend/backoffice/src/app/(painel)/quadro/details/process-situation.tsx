import Link from 'next/link';

import type { RunData } from '@/shared/api/run-contract';
import { ChildLinkAnchor } from '@/shared/process/child-wait';
import { ProcessMoment } from '@/shared/process/process-moment';
import { INCIDENTS_HREF } from '@/shared/process/run-links';
import type { RunSituation, RunSituationKind } from './run-situation-model';

const SITUATION_STYLE: Readonly<Record<RunSituationKind, string>> = {
  saved: 'border-secondary-subtle',
  'start-pending': 'border-info',
  'waiting-decision': 'border-primary',
  running: 'border-secondary-subtle',
  'waiting-signal': 'border-info',
  'waiting-message': 'border-info',
  'waiting-timer': 'border-info',
  incident: 'border-danger',
  'waiting-child': 'border-info',
  'running-activity': 'border-info',
  'pause-requested': 'border-warning',
  'resume-requested': 'border-warning',
  paused: 'border-warning',
  cancelling: 'border-warning',
  compensating: 'border-warning',
  failed: 'border-danger',
  ended: 'border-secondary-subtle',
  'capacity-waiting': 'border-info',
  'capacity-expired': 'border-danger',
};

function triggerText(run: RunData): string {
  return run.trigger === 'manual'
    ? 'iniciado à mão no cartão'
    : 'iniciado pela coluna do vínculo';
}

export interface ProcessSituationProps {
  readonly situation: RunSituation;
  readonly run: RunData | null;
}

/**
 * A situação do processo do card em quatro linhas: o que é, a causa, a última mudança e a próxima ação; na espera por
 * vaga, também a chegada à fila e o prazo, na espera por temporizador, o vencimento, na espera por sinal ou por mensagem,
 * o prazo e, na etapa que precisa de intervenção, o link para a tela das intervenções e, na que espera uma execução filha, o link
 * para cada filha.
 */
export function ProcessSituation({
  situation,
  run,
}: Readonly<ProcessSituationProps>) {
  const {
    title,
    cause,
    lastChange,
    nextAction,
    kind,
    capacityWait,
    timerDueAt,
    signalDueAt,
    messageDueAt,
    childLinks,
  } = situation;
  return (
    <div
      className={`border-start border-3 ps-2 small ${SITUATION_STYLE[kind]}`}
    >
      <p className="fw-semibold mb-1">{title}</p>
      {run ? (
        <p className="text-body-secondary mb-1">
          {run.processName ?? 'Processo'}, versão {run.processVersion},{' '}
          {triggerText(run)}.
        </p>
      ) : null}
      <dl className="mb-0">
        <dt className="d-inline">Causa: </dt>
        <dd className="d-inline">{cause}</dd>
        {capacityWait ? (
          <>
            <div>
              <dt className="d-inline">Na fila desde: </dt>
              <dd className="d-inline">
                <ProcessMoment at={capacityWait.since} />
              </dd>
            </div>
            <div>
              <dt className="d-inline">Prazo da espera: </dt>
              <dd className="d-inline">
                <ProcessMoment at={capacityWait.deadline} />
              </dd>
            </div>
          </>
        ) : null}
        {timerDueAt ? (
          <div>
            <dt className="d-inline">Vence em: </dt>
            <dd className="d-inline">
              <ProcessMoment at={timerDueAt} />
            </dd>
          </div>
        ) : null}
        {signalDueAt ? (
          <div>
            <dt className="d-inline">Prazo do sinal: </dt>
            <dd className="d-inline">
              <ProcessMoment at={signalDueAt} />
            </dd>
          </div>
        ) : null}
        {messageDueAt ? (
          <div>
            <dt className="d-inline">Prazo da mensagem: </dt>
            <dd className="d-inline">
              <ProcessMoment at={messageDueAt} />
            </dd>
          </div>
        ) : null}
        {lastChange ? (
          <div>
            <dt className="d-inline">Última mudança: </dt>
            <dd className="d-inline">
              {lastChange.text} (
              <ProcessMoment at={lastChange.at} />)
            </dd>
          </div>
        ) : null}
        <div>
          <dt className="d-inline">Próxima ação: </dt>
          <dd className="d-inline">{nextAction}</dd>
        </div>
      </dl>
      {childLinks?.map((child) => (
        <div key={child.runId}>
          <ChildLinkAnchor child={child} several={childLinks.length > 1} />
        </div>
      ))}
      {kind === 'incident' ? (
        <Link href={INCIDENTS_HREF} className="d-inline-block mt-1">
          Abrir as intervenções
        </Link>
      ) : null}
    </div>
  );
}
