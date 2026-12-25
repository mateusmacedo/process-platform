import type { BreakDirection } from './page-breaks';

export interface OffPageConnectorProps {
  readonly letter: string;
  readonly direction: BreakDirection;
  /** Número da folha em que está o outro símbolo do par. */
  readonly otherSheet: number;
  /** De onde a ligação sai e aonde chega, como "conexão de Revisar para Aprovar". */
  readonly description: string;
  /** Com o texto embaixo do símbolo, e não ao lado, nas bordas laterais da folha. */
  readonly stacked?: boolean;
}

/** O que o símbolo diz a quem não o vê: "A: conexão de Revisar para Aprovar, continua na folha 2". */
function spokenText(props: OffPageConnectorProps): string {
  const { letter, direction, otherSheet, description } = props;
  const place =
    direction === 'out'
      ? `continua na folha ${otherSheet}`
      : `vem da folha ${otherSheet}`;
  return `${letter}: ${description}, ${place}`;
}

/**
 * O Off-Page Connector do BPMN: o símbolo do evento Link com a letra do par e o número da outra folha. A seta é cheia
 * onde a ligação sai, como no Link que lança, e vazada onde ela recomeça, como no que captura.
 */
export function OffPageConnector(props: Readonly<OffPageConnectorProps>) {
  const { letter, direction, otherSheet, stacked = false } = props;
  return (
    <span
      className={`process-off-page${stacked ? ' process-off-page--stacked' : ''}`}
    >
      <span className="visually-hidden">{spokenText(props)}</span>
      <span className="process-off-page__mark" aria-hidden="true">
        <svg
          viewBox="0 0 24 24"
          className="process-off-page__symbol"
          aria-hidden="true"
        >
          <circle cx="12" cy="12" r="11" />
          <circle cx="12" cy="12" r="8.5" />
          <path
            className={
              direction === 'out'
                ? 'process-off-page__arrow--filled'
                : undefined
            }
            d="M7 10h5V7.5l5 4.5-5 4.5V14H7z"
          />
        </svg>
        <strong>{letter}</strong>
      </span>
      <span aria-hidden="true">{`folha ${otherSheet}`}</span>
    </span>
  );
}
