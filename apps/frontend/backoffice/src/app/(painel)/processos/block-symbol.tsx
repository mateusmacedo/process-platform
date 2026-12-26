import {
  cilBolt,
  cilCheckCircle,
  cilClock,
  cilCode,
  cilEnvelopeClosed,
  cilSettings,
  cilUser,
} from '@coreui/icons';
import CIcon from '@coreui/icons-react';

import type { BlockNotation, NotationMarker } from './model/block-notation';

const MARKER_ICON: Readonly<Partial<Record<NotationMarker, string[]>>> = {
  message: cilEnvelopeClosed,
  send: cilEnvelopeClosed,
  receive: cilEnvelopeClosed,
  timer: cilClock,
  error: cilBolt,
  user: cilUser,
  approval: cilCheckCircle,
  service: cilSettings,
  script: cilCode,
};

const MARKER_SIGN: Readonly<Partial<Record<NotationMarker, string>>> = {
  'multi-instance': '|||',
  collapsed: '+',
  exclusive: '×',
  inclusive: '○',
  parallel: '+',
  loop: '↻',
};

function symbolClassName(notation: BlockNotation): string {
  const classNames = [
    'process-symbol',
    `process-symbol--${notation.shape}`,
    `process-symbol--marker-${notation.marker}`,
  ];
  if (!notation.interrupting) {
    classNames.push('process-symbol--non-interrupting');
  }
  return classNames.join(' ');
}

interface ShapeParams {
  readonly points: string;
  readonly filled: boolean;
}

/** Um polígono do marcador: vazado na captura e cheio no lançamento, como no BPMN. */
function Polygon({ points, filled }: Readonly<ShapeParams>) {
  return (
    <svg aria-hidden="true" viewBox="0 0 10 10" width="1em" height="1em">
      <polygon
        points={points}
        fill={filled ? 'currentColor' : 'none'}
        stroke="currentColor"
        strokeWidth="1"
      />
    </svg>
  );
}

const ESCALATION_POINTS = '5,0.8 8.8,9 5,5.8 1.2,9';
const SIGNAL_POINTS = '5,1 9.2,8.6 0.8,8.6';
const ERROR_POINTS = '1,9 3.4,1.6 6,5.4 9,1 6.6,8.4 4,4.6';

/** O pentágono do evento múltiplo: vazado na captura e cheio no lançamento, como no BPMN. */
function Pentagon({ filled }: Readonly<PentagonProps>) {
  return (
    <svg aria-hidden="true" viewBox="0 0 10 10" width="1em" height="1em">
      <polygon
        points="5,0.8 9.3,3.9 7.7,9 2.3,9 0.7,3.9"
        fill={filled ? 'currentColor' : 'none'}
        stroke="currentColor"
        strokeWidth="1"
      />
    </svg>
  );
}

interface PentagonProps {
  readonly filled: boolean;
}

/**
 * O envelope cheio do lançamento de mensagem, como no BPMN.
 *
 * WHY: o conjunto livre do CoreUI só tem o envelope vazado; o vão entre a aba e o corpo é a dobra, em qualquer tema.
 */
function FilledEnvelope() {
  return (
    <svg aria-hidden="true" viewBox="0 0 10 10" width="1em" height="1em">
      <path
        d="M0.8 1.8H9.2L5 5.2Z M0.8 3L5 6.4L9.2 3V8.2H0.8Z"
        fill="currentColor"
      />
    </svg>
  );
}

/** O círculo cheio do Fim de término, como no BPMN. */
function FilledCircle() {
  return (
    <svg aria-hidden="true" viewBox="0 0 10 10" width="1em" height="1em">
      <circle cx="5" cy="5" r="4.2" fill="currentColor" />
    </svg>
  );
}

/** O marcador da Decisão por evento, como no BPMN: o círculo duplo com o pentágono vazado dentro. */
function EventGatewayMark() {
  return (
    <svg
      aria-hidden="true"
      viewBox="0 0 20 20"
      width="1.25em"
      height="1.25em"
      fill="none"
      stroke="currentColor"
    >
      <circle cx="10" cy="10" r="9.2" />
      <circle cx="10" cy="10" r="7.2" />
      <polygon points="10,5.2 14.6,8.5 12.8,13.9 7.2,13.9 5.4,8.5" />
    </svg>
  );
}

function markerContent(marker: NotationMarker) {
  if (marker === 'event-based') {
    return <EventGatewayMark />;
  }
  if (marker === 'message-throw') {
    return <FilledEnvelope />;
  }
  if (marker === 'terminate') {
    return <FilledCircle />;
  }
  if (marker === 'error-throw') {
    return <Polygon points={ERROR_POINTS} filled />;
  }
  if (marker === 'multiple' || marker === 'multiple-throw') {
    return <Pentagon filled={marker === 'multiple-throw'} />;
  }
  if (marker === 'escalation' || marker === 'escalation-throw') {
    const filled = marker === 'escalation-throw';
    return <Polygon points={ESCALATION_POINTS} filled={filled} />;
  }
  if (marker === 'signal' || marker === 'signal-throw') {
    const filled = marker === 'signal-throw';
    return <Polygon points={SIGNAL_POINTS} filled={filled} />;
  }
  const icon = MARKER_ICON[marker];
  if (icon) {
    return <CIcon icon={icon} />;
  }
  return MARKER_SIGN[marker] ?? null;
}

/**
 * Os marcadores que o BPMN agrupa no centro da base da atividade. Os demais dizem o tipo dela, no canto superior
 * esquerdo, e não precisam entrar aqui.
 */
const BASE_MARKERS = new Set<NotationMarker>(['multi-instance', 'collapsed']);

/** Em que lugar da atividade o marcador fica: no canto superior esquerdo ou no centro da base. */
export type MarkerPlace = 'corner' | 'base';

export function markerPlace(marker: NotationMarker): MarkerPlace {
  return BASE_MARKERS.has(marker) ? 'base' : 'corner';
}

export interface BlockMarkerProps {
  readonly marker: NotationMarker;
}

/** Só o marcador, sem a forma: é o que a atividade do canvas leva dentro dela. Quem o usa o esconde do leitor de tela. */
export function BlockMarker({ marker }: Readonly<BlockMarkerProps>) {
  const content = markerContent(marker);
  if (content === null) {
    return null;
  }
  return (
    <span className={`process-marker process-marker--${marker}`}>
      {content}
    </span>
  );
}

/** A folha com o canto superior direito dobrado, que é a forma do objeto de dados. */
function Sheet() {
  return (
    <svg
      aria-hidden="true"
      className="process-symbol__sheet"
      viewBox="0 0 24 32"
    >
      <path d="M 0.5 0.5 H 16 L 23.5 8 V 31.5 H 0.5 Z" />
      <path d="M 16 0.5 V 8 H 23.5" />
    </svg>
  );
}

export interface BlockSymbolProps {
  readonly notation: BlockNotation;
  /** A dica ao passar o ponteiro sobre a forma. */
  readonly title?: string;
}

/**
 * O símbolo de um bloco na notação inspirada em BPMN: a forma do elemento com o marcador dentro. É o desenho pequeno da
 * biblioteca e do seletor e, no canvas, a própria forma dos eventos e dos desvios. É decorativo, porque o nome do bloco,
 * ao lado, já diz o que ele é.
 */
export function BlockSymbol({ notation, title }: Readonly<BlockSymbolProps>) {
  return (
    <span
      aria-hidden="true"
      className={symbolClassName(notation)}
      title={title}
    >
      {notation.shape === 'gateway' ? (
        <span className="process-symbol__diamond" />
      ) : null}
      {notation.shape === 'data-object' ? <Sheet /> : null}
      <BlockMarker marker={notation.marker} />
    </span>
  );
}
