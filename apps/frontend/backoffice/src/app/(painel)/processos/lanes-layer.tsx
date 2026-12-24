import { useNodes, useReactFlow, ViewportPortal } from '@xyflow/react';
import { type KeyboardEvent, type PointerEvent, useRef } from 'react';

import {
  type Lane,
  laneBands,
  MAX_LANE_WIDTH,
  MIN_LANE_WIDTH,
} from './model/document';
import { GRID_STEP } from './model/geometry';

/** Folga da raia acima do primeiro bloco, onde fica o nome dela, e abaixo do último. */
const LANE_MARGIN = 4 * GRID_STEP;

/** Onde a raia termina quando os blocos acabam antes, para sobrar lugar onde soltar os próximos. */
const LANE_MIN_BOTTOM = 30 * GRID_STEP;

/** WHY: a raia vizinha começa sobre a borda direita desta; sem a sobreposição, as duas bordas viram uma linha grossa. */
const SHARED_BORDER = 1;

interface LaneExtent {
  readonly top: number;
  readonly height: number;
}

/**
 * WHY: a raia é um retângulo fechado em volta do processo, então o comprimento vem dos blocos do nível mostrado. Um
 * comprimento fixo deixa as bordas de cima e de baixo fora da tela ou no meio do desenho.
 */
function useLaneExtent(): LaneExtent {
  const nodes = useNodes();
  const { getNodesBounds } = useReactFlow();
  if (nodes.length === 0) {
    return { top: 0, height: LANE_MIN_BOTTOM };
  }
  const blocks = getNodesBounds(nodes);
  const top = Math.min(0, blocks.y - LANE_MARGIN);
  const blocksBottom = blocks.y + blocks.height;
  const bottom = Math.max(LANE_MIN_BOTTOM, blocksBottom + LANE_MARGIN);
  return { top, height: bottom - top };
}

export interface LaneResize {
  readonly laneId: string;
  /** Largura pedida, em pixels do canvas. */
  readonly width: number;
}

interface DragOrigin {
  /** Posição do ponteiro na tela quando o arraste começou. */
  readonly startX: number;
  readonly startWidth: number;
}

interface LaneResizerProps {
  readonly lane: Lane;
  /** Borda direita da raia no canvas. */
  readonly right: number;
  readonly extent: LaneExtent;
  readonly onResize: (change: LaneResize) => void;
}

/**
 * Alça na borda direita da raia. Arrastar muda a largura; pelo teclado, as setas mudam um passo da grade por vez. O
 * pedido vai a cada movimento, e quem recebe decide o que a raia aceita (o mínimo, o teto e o conteúdo dela).
 *
 * NOTE: com a captura do ponteiro, o arraste continua mesmo quando ele sai de cima da alça, que é estreita.
 *
 * WHY: o ponteiro anda em pixels da tela, e a largura é do canvas, que pode estar com zoom.
 */
function LaneResizer({
  lane,
  right,
  extent,
  onResize,
}: Readonly<LaneResizerProps>) {
  const { getZoom } = useReactFlow();
  const origin = useRef<DragOrigin | null>(null);

  function handlePointerDown(event: PointerEvent<HTMLDivElement>) {
    origin.current = { startX: event.clientX, startWidth: lane.width };
    event.currentTarget.setPointerCapture?.(event.pointerId);
  }

  function handlePointerMove(event: PointerEvent<HTMLDivElement>) {
    const start = origin.current;
    if (!start) {
      return;
    }
    const moved = (event.clientX - start.startX) / getZoom();
    onResize({ laneId: lane.id, width: start.startWidth + moved });
  }

  function handlePointerEnd(event: PointerEvent<HTMLDivElement>) {
    origin.current = null;
    event.currentTarget.releasePointerCapture?.(event.pointerId);
  }

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'ArrowRight') {
      event.preventDefault();
      onResize({ laneId: lane.id, width: lane.width + GRID_STEP });
    }
    if (event.key === 'ArrowLeft') {
      event.preventDefault();
      onResize({ laneId: lane.id, width: lane.width - GRID_STEP });
    }
  }

  return (
    // biome-ignore lint/a11y/useSemanticElements: o divisor que se move é o padrão ARIA de "window splitter"; um <hr> não recebe foco nem valor.
    <div
      role="separator"
      tabIndex={0}
      aria-orientation="vertical"
      aria-label={`Largura da raia ${lane.name}`}
      aria-valuenow={lane.width}
      aria-valuemin={MIN_LANE_WIDTH}
      aria-valuemax={MAX_LANE_WIDTH}
      className="process-lane-resizer nodrag nopan"
      style={{ left: right, ...extent }}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerEnd}
      onPointerCancel={handlePointerEnd}
      onKeyDown={handleKeyDown}
    />
  );
}

export interface LanesLayerProps {
  readonly lanes: readonly Lane[];
  /** Pedido de nova largura para uma raia; sem ele as raias não têm alça. */
  readonly onResizeLane?: (change: LaneResize) => void;
}

function LaneShapes({ lanes, onResizeLane }: Readonly<LanesLayerProps>) {
  const extent = useLaneExtent();
  const bands = laneBands(lanes);
  return (
    <ViewportPortal>
      <div className="process-lanes" aria-hidden="true">
        {bands.map(({ lane, left }) => (
          <div
            key={lane.id}
            className="process-lane"
            style={{ left, width: lane.width + SHARED_BORDER, ...extent }}
          >
            <span className="process-lane__name">{lane.name}</span>
          </div>
        ))}
      </div>
      {onResizeLane ? (
        <div className="process-lane-resizers">
          {bands.map(({ lane, left }) => (
            <LaneResizer
              key={lane.id}
              lane={lane}
              right={left + lane.width}
              extent={extent}
              onResize={onResizeLane}
            />
          ))}
        </div>
      ) : null}
    </ViewportPortal>
  );
}

/**
 * As raias como retângulos fechados no fundo do canvas, com o nome do papel dentro, no topo; acompanham o zoom e a
 * navegação. Quem recebe o pedido de largura ganha, na borda direita de cada raia, a alça que a muda: o editor grava no
 * desenho, e o diagrama da execução só arruma a tela.
 */
export function LanesLayer(props: Readonly<LanesLayerProps>) {
  if (props.lanes.length === 0) {
    return null;
  }
  return <LaneShapes {...props} />;
}
