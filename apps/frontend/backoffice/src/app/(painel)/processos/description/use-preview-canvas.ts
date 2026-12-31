import { NodeChangeset, useReactFlow, useViewportStore } from '@xyflow/react';
import {
  type SyntheticEvent,
  useEffect,
  useEffectEvent,
  useRef,
  useState,
} from 'react';

import type { ProcessNode } from '../process-graph';
import { WHOLE_DRAWING_VIEW } from '../whole-drawing-view';
import type { CanvasPreview } from './canvas-preview';

const PROPOSED_CLASS = 'process-editor__proposed';
const PAN_MS = 300;
const MARGIN = 120;
const MINIMAP = '.react-flow__minimap';

export interface PreviewNodesParams {
  readonly preview: CanvasPreview | undefined;
  /** Os nós do nível já no formato de exibição. */
  readonly nodes: ProcessNode[];
}

function proposedNode(node: ProcessNode): ProcessNode {
  return {
    ...node,
    className: PROPOSED_CLASS,
    ariaLabel: `Proposta: ${node.ariaLabel ?? node.id}`,
  };
}

interface View {
  readonly source: ProcessNode[] | null;
  readonly nodes: ProcessNode[];
}

interface Shown {
  readonly preview: CanvasPreview;
  readonly source: ProcessNode[];
  readonly before: ProcessNode[];
}

/** Os nós da prévia, sem edição e com as medidas que o React Flow já tinha tirado. */
function shownNodes({ preview, source, before }: Shown): ProcessNode[] {
  const sizes = new Map(before.map((node) => [node.id, node.measured]));
  return source.map((node) => {
    const base = preview.proposedIds.has(node.id) ? proposedNode(node) : node;
    return {
      ...base,
      measured: sizes.get(node.id) ?? node.measured,
      draggable: false,
      selectable: false,
      connectable: false,
      deletable: false,
    };
  });
}

/**
 * Os nós do canvas enquanto há proposta. As medidas do React Flow ficam aqui, sem tocar o documento do editor.
 */
export function usePreviewNodes({ preview, nodes }: PreviewNodesParams) {
  const [view, setView] = useState<View>({ source: null, nodes: [] });
  if (preview !== undefined && view.source !== nodes) {
    const before = view.nodes;
    setView({
      source: nodes,
      nodes: shownNodes({ preview, source: nodes, before }),
    });
  }

  const onPreviewChange = (changes: NodeChangeset<ProcessNode>) => {
    const sizes = changes.getByType('dimensions');
    if (sizes.length > 0) {
      setView((current) => ({
        source: current.source,
        nodes: new NodeChangeset<ProcessNode>(sizes).applyTo([
          ...current.nodes,
        ]),
      }));
    }
  };

  return {
    previewNodes: preview === undefined ? null : view.nodes,
    onPreviewChange,
  };
}

interface CanvasSize {
  readonly width: number;
  readonly height: number;
}

/** Sem espaço além da margem não há o que seguir, e centralizar um canvas sem medida produz coordenada inválida. */
function tooSmall({ width, height }: CanvasSize): boolean {
  return width <= MARGIN || height <= MARGIN;
}

function reducedMotion(): boolean {
  return (
    window.matchMedia?.('(prefers-reduced-motion: reduce)').matches === true
  );
}

function sameIds(
  known: ReadonlySet<string>,
  shown: ReadonlySet<string>,
): boolean {
  return known.size === shown.size && [...known].every((id) => shown.has(id));
}

/**
 * Leva a câmera ao bloco proposto que nasceu fora da vista e, quando a geração ou a prévia termina, ao desenho
 * inteiro, só enquanto a pessoa não mexeu nela. Com a geração terminada, enquadra de novo se os blocos mudam.
 *
 * NOTE: `markMoved` recebe o evento do `onMoveStart`, que é nulo quando o movimento veio do código. O React Flow move
 * por código também no zoom pelos botões e no minimapa: os botões chamam `takeOver`, e o minimapa, que não repassa
 * eventos, é ouvido no canvas por `takeOverOnMinimap`.
 */
export function usePreviewCamera(preview: CanvasPreview | undefined) {
  const { getViewport, setCenter, fitView } = useReactFlow();
  const width = useViewportStore((state) => state.width);
  const height = useViewportStore((state) => state.height);
  const moved = useRef(false);
  const seen = useRef<ReadonlySet<string>>(new Set());
  const wasComplete = useRef(false);

  const follow = useEffectEvent((shown: CanvasPreview | undefined) => {
    const known = seen.current;
    const knownComplete = wasComplete.current;
    seen.current = shown?.proposedIds ?? new Set();
    wasComplete.current = shown?.complete === true;
    const ended = shown === undefined && known.size > 0;
    const settled =
      shown?.complete === true &&
      !(knownComplete && sameIds(known, shown.proposedIds));
    if (ended || settled) {
      if (!moved.current && !tooSmall({ width, height })) {
        void fitView(WHOLE_DRAWING_VIEW);
      }
      return;
    }
    const arrived = shown?.graph.nodes.findLast(
      (node) => shown.proposedIds.has(node.id) && !known.has(node.id),
    );
    if (arrived === undefined || moved.current || tooSmall({ width, height })) {
      return;
    }
    const { x, y, zoom } = getViewport();
    const left = arrived.position.x * zoom + x;
    const top = arrived.position.y * zoom + y;
    const inside =
      left >= 0 && top >= 0 && left <= width - MARGIN && top <= height - MARGIN;
    if (!inside) {
      void setCenter(arrived.position.x, arrived.position.y, {
        zoom,
        duration: reducedMotion() ? 0 : PAN_MS,
      });
    }
  });

  useEffect(() => follow(preview), [preview]);

  const takeOver = () => {
    moved.current = true;
  };

  return {
    takeOver,
    takeOverOnMinimap: ({ target }: SyntheticEvent) => {
      if (target instanceof Element && target.closest(MINIMAP) !== null) {
        takeOver();
      }
    },
    markMoved: (event: unknown) => {
      if (event) {
        takeOver();
      }
    },
  };
}
