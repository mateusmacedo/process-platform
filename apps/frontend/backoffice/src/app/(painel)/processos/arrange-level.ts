import { type EditorDocument, updateLevel } from './editor-document';
import { autoLayout } from './model/auto-layout';
import type { ProcessPath } from './model/subprocess';

export interface ArrangeLevelParams {
  readonly document: EditorDocument;
  readonly path: ProcessPath;
}

/** O nível aberto organizado de cima para baixo; só o nível de cima tem raias. */
export function arrangeLevel({
  document,
  path,
}: ArrangeLevelParams): EditorDocument {
  const atRoot = path.length === 0;
  const lanes = atRoot ? document.lanes : [];
  let laidOutLanes = lanes;
  const laidOut = updateLevel({
    document,
    path,
    update: (graph) => {
      const result = autoLayout({ graph, lanes });
      laidOutLanes = result.lanes;
      return result.graph;
    },
  });
  return atRoot ? { ...laidOut, lanes: laidOutLanes } : laidOut;
}
