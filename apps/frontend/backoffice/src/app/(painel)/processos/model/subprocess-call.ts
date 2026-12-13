import type { CalledProcess, InnerProcess } from './blocks';
import { parseDocument } from './draft';

/** Um processo do catálogo com versões ativas, que outro processo pode chamar; o texto de cada versão se lê ao escolher. */
export interface CallableProcess {
  readonly definitionId: string;
  readonly name: string;
  /** Os números das versões publicadas e ativas. */
  readonly versions: readonly number[];
}

export interface CallPatchParams {
  /** A versão escolhida: o processo, o nome dele e o número. */
  readonly called: CalledProcess;
  /** Texto do desenho como foi publicado, lido do serviço ao escolher. */
  readonly documentText: string;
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
 *
 * NOTE: o limite de níveis de subprocesso é da validação do `process` (`call-too-deep`), que o painel mostra como
 * problema do bloco; a escolha da versão não o confere mais.
 */
export function callPatch(params: CallPatchParams): CallPatch {
  const { called, documentText } = params;
  const reading = parseDocument(documentText);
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
  return {
    ok: true,
    patch: { called, process },
  };
}
