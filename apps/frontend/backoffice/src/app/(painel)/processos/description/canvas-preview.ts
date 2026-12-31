import { type EditorDocument, levelGraph } from '../editor-document';
import type { Lane, ProcessDocument } from '../model/document';
import { graphAt, type ProcessPath } from '../model/subprocess';
import { type ProcessGraph, toProcessGraph } from '../process-graph';
import { describedLevel } from './described-level';
import { editorDocumentOf } from './use-apply-proposal';

/** O nível aberto com a proposta desenhada sobre o rascunho; não entra no histórico. */
export interface CanvasPreview {
  readonly graph: ProcessGraph;
  readonly lanes: readonly Lane[];
  readonly proposedIds: ReadonlySet<string>;
  /** A geração terminou, e nenhum bloco ainda vai chegar. */
  readonly complete: boolean;
}

export interface CanvasPreviewParams {
  readonly current: EditorDocument;
  readonly proposed: ProcessDocument;
  readonly levelPath: ProcessPath;
  readonly proposedIds: readonly string[];
  readonly complete: boolean;
  /** Desenha como o aplicar vai deixar; sem isso, como a proposta chegou. */
  readonly arranged: boolean;
}

export function canvasPreviewOf({
  current,
  proposed,
  levelPath,
  proposedIds,
  complete,
  arranged,
}: CanvasPreviewParams): CanvasPreview | null {
  const level = graphAt({ root: proposed.graph, path: levelPath });
  if (level === undefined || proposedIds.length === 0) {
    return null;
  }
  const change = { current, proposed };
  const drawn = arranged
    ? describedLevel(levelPath)(change)
    : editorDocumentOf(change);
  return {
    graph: toProcessGraph(levelGraph({ document: drawn, path: levelPath })),
    lanes: drawn.lanes,
    proposedIds: new Set(proposedIds),
    complete,
  };
}
