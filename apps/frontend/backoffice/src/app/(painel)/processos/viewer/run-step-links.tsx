import { useId } from 'react';
import type {
  AttachedException,
  BlockRef,
  StepConnection,
} from './step-details';

interface RunStepConnectionsProps {
  readonly title: string;
  readonly connections: readonly StepConnection[];
  readonly onSelectBlock: (nodeId: string) => void;
}

/** Os blocos ligados ao selecionado, de um dos lados; cada um leva a seleção para ele. */
export function RunStepConnections({
  title,
  connections,
  onSelectBlock,
}: Readonly<RunStepConnectionsProps>) {
  const titleId = useId();
  if (connections.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        {title}
      </h4>
      <ul className="list-unstyled d-grid gap-1 small mb-0">
        {connections.map((connection) => (
          <li key={connection.edgeId}>
            <button
              type="button"
              className="btn btn-link btn-sm p-0 text-start"
              onClick={() => onSelectBlock(connection.nodeId)}
            >
              {connection.name}
            </button>
            {connection.label ? (
              <span className="text-body-secondary">
                {` · ${connection.label}`}
              </span>
            ) : null}
            {connection.taken ? (
              <span className="text-success-emphasis"> · percorrido</span>
            ) : null}
          </li>
        ))}
      </ul>
    </section>
  );
}

interface RunStepOwnerProps {
  readonly owner: BlockRef | undefined;
  readonly onSelectBlock: (nodeId: string) => void;
}

/** A etapa a que a exceção selecionada está presa. */
export function RunStepOwner({
  owner,
  onSelectBlock,
}: Readonly<RunStepOwnerProps>) {
  if (owner === undefined) {
    return null;
  }
  return (
    <p className="small mb-2">
      <span className="fw-semibold">Presa à etapa: </span>
      <button
        type="button"
        className="btn btn-link btn-sm p-0 align-baseline"
        onClick={() => onSelectBlock(owner.nodeId)}
      >
        {owner.name}
      </button>
    </p>
  );
}

interface RunStepExceptionsProps {
  readonly exceptions: readonly AttachedException[];
  readonly onSelectBlock: (nodeId: string) => void;
}

/** As exceções presas à etapa selecionada: o gatilho de cada uma, se a execução desviou por ela e para onde leva. */
export function RunStepExceptions({
  exceptions,
  onSelectBlock,
}: Readonly<RunStepExceptionsProps>) {
  const titleId = useId();
  if (exceptions.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Exceções desta etapa
      </h4>
      <ul className="list-unstyled d-grid gap-1 small mb-0">
        {exceptions.map((exception) => (
          <li key={exception.nodeId}>
            <button
              type="button"
              className="btn btn-link btn-sm p-0 text-start"
              onClick={() => onSelectBlock(exception.nodeId)}
            >
              {exception.name}
            </button>
            <span className="text-body-secondary">
              {` · ${exception.trigger}`}
            </span>
            {exception.raised ? (
              <span className="text-danger-emphasis"> · acionada</span>
            ) : null}
            {exception.leadsTo.length > 0 ? (
              <span className="d-block text-body-secondary">
                {`Leva a ${exception.leadsTo.join(', ')}`}
              </span>
            ) : null}
          </li>
        ))}
      </ul>
    </section>
  );
}
