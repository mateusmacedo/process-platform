import { useId } from 'react';
import {
  type KeyReading,
  type KeyView,
  keyViews,
} from './model/correlation-view';
import type { Declarations } from './model/declarations';

interface KeyFactsProps {
  readonly view: KeyView;
  readonly withoutValueNote: string;
}

/** Por que a chave calculada pelos dados ainda não tem valor: não é falha, e ela se preenche quando o dado existir. */
function MissingData({ view, withoutValueNote }: Readonly<KeyFactsProps>) {
  return (
    <p className="text-body-secondary mb-0">
      {`Ainda sem valor: o processo não tem um dado que sirva para ${view.missing.join(', ')}. A chave se preenche sozinha quando ele existir. ${withoutValueNote}`}
    </p>
  );
}

/** O valor de cada propriedade da chave ou por que ela ainda não tem um. */
function KeyFacts(props: Readonly<KeyFactsProps>) {
  const { view, withoutValueNote } = props;
  if (view.calculated && view.situation === 'without-value') {
    return <MissingData {...props} />;
  }
  if (view.situation === 'free') {
    return (
      <p className="text-body-secondary mb-0">
        Ainda sem valor: a primeira mensagem enviada ou recebida a preenche.
      </p>
    );
  }
  if (view.situation === 'without-value') {
    return (
      <p className="text-danger mb-0">
        {`Sem valor: não foi possível calcular ${view.missing.join(', ')}. ${withoutValueNote}`}
      </p>
    );
  }
  return (
    <dl className="kanban-process__facts mb-0">
      {view.entries.map((entry) => (
        <div key={entry.label}>
          <dt>{entry.label}</dt>
          <dd>{entry.value}</dd>
        </div>
      ))}
    </dl>
  );
}

export interface CorrelationKeysProps {
  /** As definições da versão, de onde saem as chaves e os nomes delas. */
  readonly declarations: Declarations;
  readonly readings: readonly KeyReading[];
  /** O que a chave sem valor muda para quem lê esta tela. */
  readonly withoutValueNote: string;
  readonly className?: string;
}

/**
 * As chaves de correlação e o valor de cada uma, que dizem quais mensagens chegam à execução. Sem chave declarada nem
 * preenchida, nada aparece.
 */
export function CorrelationKeys({
  declarations,
  readings,
  withoutValueNote,
  className,
}: Readonly<CorrelationKeysProps>) {
  const titleId = useId();
  const views = keyViews({ declarations, readings });
  if (views.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className={className}>
      <h3 id={titleId} className="h6 mb-1">
        Chaves de correlação
      </h3>
      <ul className="list-unstyled d-grid gap-2 small mb-0">
        {views.map((view) => (
          <li key={view.id} aria-label={`Chave ${view.name}`}>
            <span className="fw-semibold">{view.name}</span>
            {view.calledBy === undefined ? null : (
              <span className="text-body-secondary">
                {`, do processo chamado em ${view.calledBy.name}`}
              </span>
            )}
            {view.calculated ? (
              <span className="d-block text-body-secondary">
                Calculada pelos dados do processo: muda quando eles mudam.
              </span>
            ) : null}
            <KeyFacts view={view} withoutValueNote={withoutValueNote} />
          </li>
        ))}
      </ul>
    </section>
  );
}
