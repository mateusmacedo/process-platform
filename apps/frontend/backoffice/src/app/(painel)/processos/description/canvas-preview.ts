import type { ProcessDocument } from '../model/document';
import { graphAt } from '../model/subprocess';
import { type ProcessGraph, toProcessGraph } from '../process-graph';

/** O nível aberto com a proposta desenhada sobre o rascunho; não entra no histórico. */
export interface CanvasPreview {
  readonly graph: ProcessGraph;
  readonly proposedIds: ReadonlySet<string>;
}

export interface CanvasPreviewParams {
  readonly document: ProcessDocument;
  readonly levelPath: readonly string[];
  readonly proposedIds: readonly string[];
}

export function canvasPreviewOf({
  document,
  levelPath,
  proposedIds,
}: CanvasPreviewParams): CanvasPreview | null {
  const level = graphAt({ root: document.graph, path: levelPath });
  if (level === undefined || proposedIds.length === 0) {
    return null;
  }
  return { graph: toProcessGraph(level), proposedIds: new Set(proposedIds) };
}
