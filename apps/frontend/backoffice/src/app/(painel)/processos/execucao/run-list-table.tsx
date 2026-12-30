import type { RunData } from '@/shared/api/run-contract';
import { runDiagramHref } from '@/shared/process/run-links';
import { PanelLink } from '@/shared/ui/panel-link';

import type { CardSubjects } from '../use-card-subjects';
import { runProcessText, runStatusText } from './run-texts';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

interface MomentProps {
  /** Data e hora, ISO 8601. */
  readonly at: string;
}

function Moment({ at }: Readonly<MomentProps>) {
  const date = new Date(at);
  if (Number.isNaN(date.getTime())) {
    return <>—</>;
  }
  return <time dateTime={at}>{moment.format(date)}</time>;
}

interface RunCardProps {
  readonly run: RunData;
  readonly subjects: CardSubjects;
}

/** O cartão da execução: o link que o abre no quadro, ou por que ele não aparece. */
function RunCard({ run, subjects }: Readonly<RunCardProps>) {
  const card = subjects.card(run.cardId);
  if (card === undefined) {
    return <span className="text-body-secondary">Carregando…</span>;
  }
  if (card === null) {
    return <span className="text-body-secondary">Cartão indisponível</span>;
  }
  return <PanelLink href={card.href}>{card.label}</PanelLink>;
}

interface RunProcessProps {
  readonly run: RunData;
}

/** O processo da execução e, quando ela é filha, o selo com o link da execução mãe. */
function RunProcess({ run }: Readonly<RunProcessProps>) {
  return (
    <>
      {runProcessText(run)}
      {run.parentRunId === null ? null : (
        <div className="small text-body-secondary">
          Filha da{' '}
          <PanelLink
            href={runDiagramHref(run.parentRunId)}
            aria-label={`Ver a execução mãe de ${runProcessText(run)}`}
          >
            execução mãe
          </PanelLink>
        </div>
      )}
    </>
  );
}

export interface RunListTableProps {
  readonly runs: readonly RunData[];
  readonly subjects: CardSubjects;
}

/**
 * Tabela das execuções, uma por linha, com o processo (e, na filha, o link da execução mãe), a situação, o cartão, o
 * quadro e o link do diagrama.
 */
export function RunListTable({ runs, subjects }: Readonly<RunListTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">Execuções de processo</caption>
        <thead>
          <tr>
            <th scope="col">Processo</th>
            <th scope="col">Situação</th>
            <th scope="col">Cartão</th>
            <th scope="col">Quadro</th>
            <th scope="col">Iniciada em</th>
            <th scope="col">
              <span className="visually-hidden">Ações</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {runs.map((run) => (
            <tr key={run.runId}>
              <td>
                <RunProcess run={run} />
              </td>
              <td>{runStatusText(run)}</td>
              <td>
                <RunCard run={run} subjects={subjects} />
              </td>
              <td>{subjects.boardName(run.boardId) ?? '—'}</td>
              <td>
                <Moment at={run.startedAt} />
              </td>
              <td>
                <PanelLink
                  href={runDiagramHref(run.runId)}
                  aria-label={`Ver o diagrama da execução de ${runProcessText(run)}`}
                >
                  Ver diagrama
                </PanelLink>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
