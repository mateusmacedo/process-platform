import { useId } from 'react';
import { MultilineText } from '@/shared/process/multiline-text';
import type { RunEvent } from '@/shared/process/step-marks';
import type { StepDetails } from './step-details';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

/** Data e hora curtas, no fuso de quem vê; vazio quando o instante é ilegível. */
function momentText(at: string): string {
  const date = new Date(at);
  return Number.isNaN(date.getTime()) ? '' : moment.format(date);
}

interface WithDetailParams {
  readonly text: string;
  /** O que o motor registrou junto: o ramo, o desfecho ou a observação dele. */
  readonly detail: string | undefined;
}

function withDetail({ text, detail }: WithDetailParams): string {
  return detail ? `${text}: ${detail}` : text;
}

/** O registro da trilha dito de dentro da etapa: sem repetir o nome dela, que já é o título do painel. */
function eventText(event: RunEvent): string {
  const { detail } = event;
  switch (event.kind) {
    case 'started':
      return withDetail({ text: 'Processo iniciado', detail });
    case 'race-won':
      return withDetail({ text: 'Primeiro evento a ocorrer', detail });
    case 'race-lost':
      return withDetail({ text: 'Saiu da espera', detail });
    case 'step':
      return withDetail({ text: 'Concluída', detail });
    case 'choice':
      return withDetail({ text: 'Caminho escolhido', detail });
    case 'approval':
      return withDetail({ text: 'Parecer', detail });
    case 'event':
      return withDetail({ text: 'Evento de borda acionado', detail });
    case 'boundary-triggered':
      return withDetail({ text: 'Evento de borda disparado', detail });
    case 'path-ended':
      return withDetail({ text: 'Caminho encerrado', detail });
    case 'terminated':
      return withDetail({ text: 'Término, encerrou tudo', detail });
    case 'withdrawn':
      return 'Encerrada por um Fim com término';
    case 'finished':
      return withDetail({ text: 'Fim do processo', detail });
    case 'cancelled':
      return withDetail({ text: 'Processo cancelado', detail });
    case 'delegated':
      return 'Entregue a um card filho';
    case 'paused':
      return 'Processo pausado';
    case 'resumed':
      return 'Processo retomado';
    case 'milestone':
      return withDetail({ text: 'Marco alcançado', detail });
    case 'rule':
      return withDetail({ text: 'Regra', detail });
    case 'loop':
      return withDetail({ text: 'Passagem pelo laço', detail });
    case 'error-thrown':
      return withDetail({ text: 'Erro lançado', detail });
    case 'error-caught':
      return withDetail({ text: 'Erro capturado', detail });
    case 'escalation-thrown':
      return withDetail({ text: 'Escalação lançada', detail });
    case 'escalation-caught':
      return withDetail({ text: 'Escalação capturada', detail });
    case 'escalation-unresolved':
      return withDetail({ text: 'Escalação sem captura', detail });
    case 'signal-thrown':
      return withDetail({ text: 'Sinal lançado', detail });
    case 'signal-caught':
      return withDetail({ text: 'Sinal capturado', detail });
    case 'message-sent':
      return withDetail({ text: 'Mensagem enviada', detail });
    case 'message-caught':
      return withDetail({ text: 'Mensagem capturada', detail });
    case 'activity-cancelled':
      return withDetail({
        text: 'Atividade cancelada, e o efeito dela pode ter ocorrido',
        detail,
      });
    case 'repetition':
      return withDetail({ text: 'Repetição', detail });
  }
}

interface StepEventProps {
  readonly event: RunEvent;
}

function StepEvent({ event }: Readonly<StepEventProps>) {
  const when = momentText(event.at);
  return (
    <li>
      <span>{eventText(event)}</span>
      <span className="d-block text-body-secondary">
        {when ? <time dateTime={event.at}>{when}</time> : null}
        {event.by ? ` · por ${event.by}` : null}
      </span>
      {event.note ? <span className="d-block">{event.note}</span> : null}
    </li>
  );
}

interface RunStepRecordsProps {
  readonly details: StepDetails;
}

/** O que a etapa deixou na execução: os dados para as etapas seguintes e os registros da trilha dela. */
export function RunStepRecords({ details }: Readonly<RunStepRecordsProps>) {
  const dataId = useId();
  const eventsId = useId();
  const { entries, events } = details;
  if (entries.length === 0 && events.length === 0) {
    return (
      <p className="small text-body-secondary mb-2">
        A execução ainda não deixou dados nem registros nesta etapa.
      </p>
    );
  }
  return (
    <>
      {entries.length > 0 ? (
        <section aria-labelledby={dataId} className="mb-2">
          <h4 id={dataId} className="process-run-panel__title">
            Dados da etapa
          </h4>
          <dl className="kanban-process__facts small mb-0">
            {entries.map((entry) => (
              <div key={entry.label}>
                <dt>{entry.label}</dt>
                <dd>
                  <MultilineText text={entry.value} />
                </dd>
              </div>
            ))}
          </dl>
        </section>
      ) : null}
      {events.length > 0 ? (
        <section aria-labelledby={eventsId} className="mb-2">
          <h4 id={eventsId} className="process-run-panel__title">
            Registros
          </h4>
          <ol className="list-unstyled d-grid gap-2 small mb-0">
            {events.map((event, index) => (
              // biome-ignore lint/suspicious/noArrayIndexKey: o registro não tem identidade própria e a trilha só cresce no fim
              <StepEvent key={`${event.at}-${index}`} event={event} />
            ))}
          </ol>
        </section>
      ) : null}
    </>
  );
}
