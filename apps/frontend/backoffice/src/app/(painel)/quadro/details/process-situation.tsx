import type { RunData } from '@/shared/api/run-contract';

import type { RunSituation, RunSituationKind } from './card-run-situation';
import { ProcessMoment } from './process-moment';

const SITUATION_STYLE: Readonly<Record<RunSituationKind, string>> = {
  saved: 'border-secondary-subtle',
  'start-pending': 'border-info',
  'waiting-decision': 'border-primary',
  running: 'border-secondary-subtle',
  paused: 'border-warning',
  cancelling: 'border-warning',
  failed: 'border-danger',
  ended: 'border-secondary-subtle',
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

/** A situação do processo do card em quatro linhas: o que é, a causa, a última mudança e a próxima ação. */
export function ProcessSituation({
  situation,
  run,
}: Readonly<ProcessSituationProps>) {
  const { title, cause, lastChange, nextAction, kind } = situation;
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
    </div>
  );
}
