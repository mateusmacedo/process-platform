import { useMemo, useState } from 'react';

import type { EditorDocument } from '../editor-document';
import type { ProcessPath } from '../model/subprocess';
import { type CanvasPreview, canvasPreviewOf } from './canvas-preview';
import type { Materialization } from './model/materialize';

export interface PreviewDrawingParams {
  readonly current: EditorDocument;
  readonly chosen: Materialization;
  readonly levelPath: ProcessPath;
  readonly visible: boolean;
  readonly complete: boolean;
  readonly arranged: boolean;
  readonly working: boolean;
}

/**
 * O desenho da proposta no canvas, e o anterior enquanto o pedido seguinte não traz a primeira parte.
 *
 * WHY: o que fica retido é só o desenho, fora da proposta, para nunca poder ser aplicado. Quem chama `carryOver` é só
 * a resposta das perguntas; um pedido novo começa limpo.
 */
export function usePreviewDrawing({
  current,
  chosen,
  levelPath,
  visible,
  complete,
  arranged,
  working,
}: PreviewDrawingParams) {
  const drawing = useMemo(
    () =>
      visible
        ? canvasPreviewOf({
            current,
            proposed: chosen.document,
            levelPath,
            proposedIds: chosen.origins.map((origin) => origin.id),
            complete,
            arranged,
          })
        : null,
    [visible, current, chosen, levelPath, complete, arranged],
  );
  const [carried, setCarried] = useState<CanvasPreview | null>(null);
  if (drawing !== null && carried !== null) {
    setCarried(null);
  }
  const canvas = drawing ?? (working ? carried : null);

  return {
    canvas,
    carryOver: () => setCarried(canvas),
    drop: () => setCarried(null),
  };
}
