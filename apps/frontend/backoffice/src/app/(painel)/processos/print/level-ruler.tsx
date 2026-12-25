import type { NodeChangeset } from '@xyflow/react';
import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';

import type { ProcessNode } from '../process-graph';
import { runEdges, runNodes } from '../viewer/run-graph';
import { isMeasured, type LevelMeasure, measureLevel } from './measure-level';
import { PrintFlow } from './print-flow';
import type { PrintLevel } from './print-levels';

export interface LevelRulerProps {
  readonly level: PrintLevel;
  readonly onMeasured: (measure: LevelMeasure) => void;
}

/**
 * Desenha o nível fora da tela, em tamanho natural, só para medi-lo.
 *
 * WHY: o tamanho do bloco depende do texto dele, e a exceção fica presa à borda real da etapa; sem medir, o corte da
 * folha passaria por cima de um bloco, e o símbolo ficaria longe da linha.
 *
 * NOTE: o React Flow aplica num efeito as posições que recebe; a leitura espera o quadro seguinte, com tudo no lugar.
 */
export function LevelRuler({ level, onMeasured }: Readonly<LevelRulerProps>) {
  const hostRef = useRef<HTMLDivElement>(null);
  const [nodes, setNodes] = useState(level.graph.nodes);
  const shown = useMemo(
    () => runNodes({ nodes, marks: level.marks.nodes }),
    [nodes, level],
  );
  const edges = useMemo(
    () => runEdges({ graph: level.graph, takenEdges: level.marks.takenEdges }),
    [level],
  );
  const read = useEffectEvent(() => {
    if (hostRef.current) {
      onMeasured(
        measureLevel({ host: hostRef.current, level, nodes: shown, edges }),
      );
    }
  });

  function handleNodesChange(changes: NodeChangeset<ProcessNode>) {
    setNodes((current) => changes.applyTo([...current]));
  }

  const ready = nodes.every(isMeasured);
  useEffect(() => {
    if (!ready) {
      return;
    }
    const frame = requestAnimationFrame(() => read());
    return () => cancelAnimationFrame(frame);
  }, [ready]);

  return createPortal(
    <div ref={hostRef} className="process-print-ruler" aria-hidden="true" inert>
      <PrintFlow
        id={`process-print-ruler-${level.key}`}
        level={level}
        nodes={shown}
        edges={edges}
        onNodesChange={handleNodesChange}
      />
    </div>,
    document.body,
  );
}
