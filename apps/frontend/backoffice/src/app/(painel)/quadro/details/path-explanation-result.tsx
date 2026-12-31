import { useId } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type {
  ExplanationAction,
  ExplanationUnreadable,
  PathExplanation,
} from '@/shared/api/explanation-contract';
import { PanelLink } from '@/shared/ui/panel-link';

import type { BoardLane } from '../model/board';
import { StatementItem } from './path-explanation-statement';

const SOURCE_NAMES: Readonly<Record<ExplanationUnreadable['source'], string>> =
  {
    execution: 'a execução',
    definition: 'a definição do processo',
    tasks: 'as tarefas',
  };

function unreadableText({ source, permission }: ExplanationUnreadable): string {
  const missing = permission ? `: falta a permissão ${permission}` : '';
  return `Não foi possível ler ${SOURCE_NAMES[source]}${missing}.`;
}

interface Adjustment {
  readonly action: Extract<ExplanationAction, { kind: 'proposeAdjustment' }>;
  readonly version?: number;
}

function adjustmentHref({ action, version }: Adjustment): string {
  const query = new URLSearchParams({
    processo: action.processId,
    etapa: action.stepId,
    ajuste: '1',
  });
  if (version !== undefined) {
    query.set('versao', String(version));
  }
  return `/processos?${query.toString()}`;
}

interface ActionsProps {
  readonly explanation: PathExplanation;
  readonly onExplainRun: (runId: string) => void;
}

function Actions({ explanation, onExplainRun }: Readonly<ActionsProps>) {
  const session = useOptionalSession();
  const canAdjust = sessionAllows({
    session,
    permission: 'processes:update',
  });
  const { actions } = explanation;
  const adjustment = actions.find(
    (action) => action.kind === 'proposeAdjustment',
  );
  const opensTask = actions.some((action) => action.kind === 'openTask');
  const childRuns = actions.filter((action) => action.kind === 'explainRun');
  return (
    <div className="d-flex flex-wrap gap-2 align-items-center">
      {adjustment && canAdjust ? (
        <PanelLink
          className="small"
          href={adjustmentHref({
            action: adjustment,
            version: explanation.processVersion,
          })}
        >
          Propor ajuste no processo
        </PanelLink>
      ) : null}
      {opensTask ? (
        <PanelLink className="small" href="/processos/tarefas">
          Abrir a tarefa
        </PanelLink>
      ) : null}
      {childRuns.map((action) => (
        <button
          key={action.runId}
          type="button"
          className="btn btn-sm btn-link p-0"
          onClick={() => onExplainRun(action.runId)}
        >
          Explicar a execução filha
        </button>
      ))}
    </div>
  );
}

interface ResultProps extends ActionsProps {
  readonly lanes?: readonly BoardLane[];
}

/** O que foi registrado, o que os registros não dizem e o que não pôde ser lido, em blocos separados. */
export function ExplanationResult({
  explanation,
  onExplainRun,
  lanes,
}: Readonly<ResultProps>) {
  const recordedId = useId();
  const missingId = useId();
  const { statements, limitations, unreadable, runId } = explanation;
  const executionUnread = [...unreadable, ...limitations].some(
    (entry) => entry.source === 'execution',
  );
  return (
    <section aria-label="Explicação do caminho" className="d-grid gap-2 small">
      {runId === undefined && !executionUnread ? (
        <p className="mb-0">Este cartão ainda não tem execução.</p>
      ) : null}
      {statements.length > 0 ? (
        <div>
          <h4 id={recordedId} className="h6 small fw-semibold">
            Caminho registrado
          </h4>
          <ol aria-labelledby={recordedId} className="ps-3 mb-0">
            {statements.map((statement) => (
              <StatementItem
                key={JSON.stringify(statement)}
                statement={statement}
                version={explanation.processVersion}
                columnName={
                  lanes?.find((lane) => lane.id === statement.card?.columnId)
                    ?.title
                }
              />
            ))}
          </ol>
        </div>
      ) : null}
      {limitations.length > 0 ? (
        <div>
          <h4 id={missingId} className="h6 small fw-semibold">
            O que os registros não dizem
          </h4>
          <ul aria-labelledby={missingId} className="ps-3 mb-0">
            {limitations.map((limitation) => (
              <li key={JSON.stringify(limitation)}>{limitation.text}</li>
            ))}
          </ul>
        </div>
      ) : null}
      {unreadable.map((entry) => (
        <p key={entry.source} className="text-body-secondary mb-0">
          {unreadableText(entry)}
        </p>
      ))}
      <Actions explanation={explanation} onExplainRun={onExplainRun} />
    </section>
  );
}
