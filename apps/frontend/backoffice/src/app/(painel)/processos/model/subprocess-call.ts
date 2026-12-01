import type { CalledProcess, InnerProcess } from './blocks';
import { parseDocument } from './draft';

/** Uma versão publicada que um subprocesso pode chamar. */
export interface CallableVersion {
  readonly version: number;
  /** Texto do desenho como foi publicado. */
  readonly documentText: string;
}

/** Um processo do catálogo com versões publicadas, que outro processo pode chamar. */
export interface CallableProcess {
  readonly definitionId: string;
  readonly name: string;
  readonly versions: readonly CallableVersion[];
}

/** Quantos níveis de subprocesso a cópia pode ter; acima disso, o desenho fica pesado para abrir e executar. */
export const MAX_CALL_DEPTH = 5;

/** Profundidade dos subprocessos dentro do desenho: 0 sem nenhum, 1 com subprocesso que não tem outro dentro. */
export function nestingDepth(graph: InnerProcess): number {
  let deepest = 0;
  for (const node of graph.nodes) {
    const inner = node.data.process;
    if (inner !== undefined) {
      deepest = Math.max(deepest, 1 + nestingDepth(inner));
    }
  }
  return deepest;
}

export interface CallPatchParams {
  readonly callable: CallableProcess;
  readonly version: number;
}

export type CallPatch =
  | {
      readonly ok: true;
      readonly patch: {
        readonly called: CalledProcess;
        readonly process: InnerProcess;
      };
    }
  | { readonly ok: false; readonly message: string };

/**
 * O que o bloco recebe ao chamar a versão: a referência e a cópia congelada do desenho principal dela. WHY: copiar na
 * escolha faz o rascunho trazer o desenho de dentro, então publicar, comparar, simular e executar seguem iguais ao
 * subprocesso embutido; e não há ciclo, porque a versão copiada já está publicada e não muda.
 */
export function callPatch(params: CallPatchParams): CallPatch {
  const { callable, version } = params;
  const published = callable.versions.find((item) => item.version === version);
  const reading = published ? parseDocument(published.documentText) : null;
  if (reading === null) {
    return {
      ok: false,
      message: 'Não foi possível ler essa versão do processo.',
    };
  }
  const process: InnerProcess = {
    nodes: reading.document.graph.nodes,
    edges: reading.document.graph.edges,
  };
  if (nestingDepth(process) >= MAX_CALL_DEPTH) {
    return {
      ok: false,
      message: `Essa versão já tem ${MAX_CALL_DEPTH} níveis de subprocesso; escolha uma mais simples.`,
    };
  }
  return {
    ok: true,
    patch: {
      called: {
        definitionId: callable.definitionId,
        name: callable.name,
        version,
      },
      process,
    },
  };
}
