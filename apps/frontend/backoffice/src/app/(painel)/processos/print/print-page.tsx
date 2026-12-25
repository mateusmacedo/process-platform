import { useNodesInitialized, ViewportPortal } from '@xyflow/react';
import { useEffect, useEffectEvent } from 'react';

import type { Area } from './line-area';
import { OffPageConnector } from './off-page-connector';
import type { SheetSide } from './page-breaks';
import { PrintFlow } from './print-flow';
import type { LaneArea } from './print-pages';
import {
  HEADER_HEIGHT,
  type SheetFormat,
  scaleOf,
  sheetSize,
} from './print-paper';
import { type PlannedSheet, sheetNodes } from './print-plan';
import { placeSymbols } from './symbol-places';

/** Tamanho do texto da folha no papel, em pixels; o cabeçalho e os símbolos se medem por ele. */
const TEXT_SIZE = 12;

/** Largura visível de raia em que o nome dela ainda se lê. */
const MIN_TITLE_WIDTH = 96;

const LATERAL_SIDES: readonly SheetSide[] = ['left', 'right'];

interface SheetLanesProps {
  readonly lanes: readonly LaneArea[];
  readonly area: Area;
}

/**
 * As raias que passam pela folha, com o nome centralizado na parte que aparece nela: o corte entre duas colunas de
 * folhas não parte o nome no meio.
 */
function SheetLanes({ lanes, area }: Readonly<SheetLanesProps>) {
  const visible = lanes.filter(
    (lane) => lane.left < area.right && lane.right > area.left,
  );
  return (
    <ViewportPortal>
      <div className="process-lanes" aria-hidden="true">
        {visible.map((lane) => {
          const hiddenLeft = Math.max(0, area.left - lane.left);
          const hiddenRight = Math.max(0, lane.right - area.right);
          const width = lane.right - lane.left;
          const shown = width - hiddenLeft - hiddenRight;
          return (
            <div
              key={lane.id}
              className="process-lane"
              style={{
                left: lane.left,
                top: lane.top,
                width,
                height: lane.bottom - lane.top,
              }}
            >
              {shown < MIN_TITLE_WIDTH ? null : (
                <span
                  className="process-lane__name"
                  style={{ marginLeft: hiddenLeft, marginRight: hiddenRight }}
                >
                  {lane.name}
                </span>
              )}
            </div>
          );
        })}
      </div>
    </ViewportPortal>
  );
}

interface ReadySignalProps {
  /** A folha que só tem a ponta de uma raia não tem bloco para medir. */
  readonly hasBlocks: boolean;
  readonly onReady: () => void;
}

/** Avisa quando os blocos da folha foram medidos, que é quando as ligações entre eles aparecem. */
function ReadySignal({ hasBlocks, onReady }: Readonly<ReadySignalProps>) {
  const initialized = useNodesInitialized();
  const notify = useEffectEvent(onReady);
  const ready = initialized || !hasBlocks;
  useEffect(() => {
    if (ready) {
      notify();
    }
  }, [ready]);
  return null;
}

export interface PrintPageProps {
  /** Id do diagrama da folha, único na página inteira. */
  readonly id: string;
  readonly sheet: PlannedSheet;
  readonly total: number;
  readonly format: SheetFormat;
  /** Quanto a folha encolhe para caber na prévia; 1 é o tamanho do papel. */
  readonly zoom?: number;
  readonly onReady?: () => void;
}

/**
 * Uma folha: o nome do nível e o número dela no cabeçalho, a parte do desenho que cabe e o símbolo de cada ligação que
 * passa para outra folha.
 *
 * WHY: a folha é clara mesmo com o painel no tema escuro, porque o papel é branco.
 *
 * WHY: a prévia encolhe pelo zoom do diagrama, e não por uma transformação em volta dele; o React Flow lê a posição dos
 * pontos de ligação na tela e a dividiria pelo zoom errado.
 *
 * NOTE: a `key` do desenho é a parte que ele mostra: outra parte ou outra escala é um diagrama novo.
 */
export function PrintPage({
  id,
  sheet,
  total,
  format,
  zoom = 1,
  onReady,
}: Readonly<PrintPageProps>) {
  const { area, source } = sheet;
  const { level, measure } = source;
  const size = sheetSize(format);
  const scale = scaleOf(format);
  const drawn = scale * zoom;
  const nodes = sheetNodes(sheet);
  const edges = measure.edges.filter((edge) => sheet.edgeIds.includes(edge.id));
  const symbols = placeSymbols({ breaks: sheet.breaks, area, scale });
  const place = [area.left, area.top, area.right, area.bottom, drawn];
  return (
    <section
      className="process-print-page"
      data-coreui-theme="light"
      aria-label={`Folha ${sheet.number} de ${total}, ${level.name}`}
      style={{
        width: size.width * zoom,
        height: size.height * zoom,
        fontSize: TEXT_SIZE * zoom,
      }}
    >
      <div
        className="process-print-page__header"
        style={{ height: HEADER_HEIGHT * zoom }}
      >
        <strong>{level.name}</strong>
        <span>{`Folha ${sheet.number} de ${total}`}</span>
      </div>
      <div
        className="process-print-page__drawing"
        style={{
          width: (area.right - area.left) * drawn,
          height: (area.bottom - area.top) * drawn,
        }}
      >
        <div className="process-print-page__flow" inert>
          <PrintFlow
            key={`${level.key}:${place.join(':')}`}
            id={id}
            level={level}
            defaultNodes={nodes}
            defaultEdges={edges}
            defaultViewport={{
              x: -area.left * drawn,
              y: -area.top * drawn,
              zoom: drawn,
            }}
          >
            <SheetLanes lanes={measure.lanes} area={area} />
            {onReady ? (
              <ReadySignal hasBlocks={nodes.length > 0} onReady={onReady} />
            ) : null}
          </PrintFlow>
        </div>
        {symbols.map((symbol) => (
          <span
            key={`${symbol.letter}-${symbol.direction}`}
            className="process-print-page__symbol"
            style={{ left: symbol.x * zoom, top: symbol.y * zoom }}
          >
            <OffPageConnector
              letter={symbol.letter}
              direction={symbol.direction}
              otherSheet={symbol.otherSheet}
              description={
                level.displays.get(symbol.edgeId)?.description ?? 'conexão'
              }
              stacked={LATERAL_SIDES.includes(symbol.side)}
            />
          </span>
        ))}
      </div>
    </section>
  );
}
