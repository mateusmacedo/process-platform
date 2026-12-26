import { linkData, removeEdge } from './model/data-link-edits';
import type { LinkDataChange } from './properties/panel-commands';
import type { GraphChange } from './use-document-history';

export interface DataLinkCommandsParams {
  readonly change: (change: GraphChange) => void;
  readonly createId: () => string;
}

/** Ligar e desligar etapas de um objeto de dados pelo painel, cada um como um passo do histórico. */
export function createDataLinkCommands({
  change,
  createId,
}: Readonly<DataLinkCommandsParams>) {
  function link(request: Readonly<LinkDataChange>) {
    change({
      update: (current) => linkData({ graph: current, ...request, createId }),
    });
  }

  function unlink(edgeId: string) {
    change({ update: (current) => removeEdge({ graph: current, edgeId }) });
  }

  return { linkData: link, unlinkData: unlink };
}
