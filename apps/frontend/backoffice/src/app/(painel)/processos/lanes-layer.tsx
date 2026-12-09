import { useReactFlow, ViewportPortal } from '@xyflow/react';
import { type KeyboardEvent, type PointerEvent, useRef } from 'react';

import {
  type Lane,
  laneBands,
  MAX_LANE_WIDTH,
  MIN_LANE_WIDTH,
} from './model/document';
import { GRID_STEP } from './model/geometry';

/** Altura das colunas das raias no canvas; elas vão muito além do processo para não acabarem no meio dele. */
const LANE_DEPTH = 8000;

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
function LaneResizer({ lane, right, onResize }: Readonly<LaneResizerProps>) {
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
      style={{ left: right, height: LANE_DEPTH }}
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

/**
 * As raias como colunas no fundo do canvas, com o nome do papel no topo; acompanham o zoom e a navegação. Quem
 * recebe o pedido de largura ganha, na borda direita de cada raia, a alça que a muda: o editor grava no desenho, e o
 * diagrama da execução só arruma a tela.
 */
export function LanesLayer({ lanes, onResizeLane }: Readonly<LanesLayerProps>) {
  if (lanes.length === 0) {
    return null;
  }
  const bands = laneBands(lanes);
  return (
    <ViewportPortal>
      <div className="process-lanes" aria-hidden="true">
        {bands.map(({ lane, left }) => (
          <div
            key={lane.id}
            className="process-lane"
            style={{ left, width: lane.width, height: LANE_DEPTH }}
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
              onResize={onResizeLane}
            />
          ))}
        </div>
      ) : null}
    </ViewportPortal>
  );
}
