import { useId } from 'react';

import { ReadMore, type ReadMoreState } from '../read-more';
import type { ActivityLineView } from './use-card-readings';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

function formatMoment(at: string): string {
  const date = new Date(at);
  return Number.isNaN(date.getTime()) ? '' : moment.format(date);
}

/** Quem fez o efeito: a automação, quando foi uma; senão a pessoa ou a regra. */
function LineActor({ line }: Readonly<{ line: ActivityLineView }>) {
  if (line.automation !== undefined) {
    return (
      <span className="text-body-secondary">
        feito pela automação {line.automation},{' '}
      </span>
    );
  }
  if (!line.actor) {
    return null;
  }
  return <span className="text-body-secondary">por {line.actor}, </span>;
}

export interface ActivityListProps {
  /** Do mais recente ao mais antigo. */
  readonly lines: readonly ActivityLineView[];
  /** Só no quadro do serviço, que lê o histórico aos poucos. */
  readonly pages?: ReadMoreState;
}

/** Histórico do card, do mais recente para o mais antigo, com quem agiu quando o serviço diz. */
export function ActivityList({ lines, pages }: Readonly<ActivityListProps>) {
  const id = useId();
  const empty = lines.length === 0 && pages?.phase.kind !== 'loading';
  return (
    <section aria-labelledby={id}>
      <h3 id={id} className="h6">
        Histórico
      </h3>
      {lines.length > 0 ? (
        <ol className="list-unstyled d-grid gap-2 mb-2 small">
          {lines.map((line) => (
            <li key={line.id}>
              <span>{line.text}</span> <LineActor line={line} />
              <time dateTime={line.at} className="text-body-secondary">
                {formatMoment(line.at)}
              </time>
            </li>
          ))}
        </ol>
      ) : null}
      {empty ? (
        <p className="small text-body-secondary mb-2">Nenhum registro ainda.</p>
      ) : null}
      {pages ? (
        <ReadMore
          pages={pages}
          loadingLabel="Carregando o histórico…"
          moreLabel="Carregar registros mais antigos"
          retryLabel="Ler o histórico de novo"
        />
      ) : null}
    </section>
  );
}
