import type { ApiError } from '@/shared/api/api-result';
import type { NodeOption } from './version-nodes';

export type NodeMapEdit = Readonly<Record<string, string>>;

/** O mapa que vai ao serviço: só os nós de origem com um destino escolhido. */
export function nodeMapToSave(edit: NodeMapEdit): Record<string, string> {
  const saved: Record<string, string> = {};
  for (const [origin, target] of Object.entries(edit)) {
    if (target !== '') {
      saved[origin] = target;
    }
  }
  return saved;
}

/**
 * A edição inicial: o que o plano já mapeia, e o mesmo ID para o nó de origem que existe no destino, quando o plano não
 * diz nada sobre ele.
 */
export function initialNodeMap(
  planned: Readonly<Record<string, string>>,
  origin: readonly NodeOption[],
  target: readonly NodeOption[],
): NodeMapEdit {
  const targetIds = new Set(target.map((node) => node.id));
  const edit: Record<string, string> = {};
  for (const node of origin) {
    const mapped = planned[node.id];
    if (mapped !== undefined) {
      edit[node.id] = mapped;
    } else {
      edit[node.id] = targetIds.has(node.id) ? node.id : '';
    }
  }
  return edit;
}

/** Os nós de origem cujo ID não existe no destino; a tela destaca esses. */
export function idsWithoutSameId(
  origin: readonly NodeOption[],
  target: readonly NodeOption[],
): ReadonlySet<string> {
  const targetIds = new Set(target.map((node) => node.id));
  return new Set(
    origin.map((node) => node.id).filter((id) => !targetIds.has(id)),
  );
}

const HTTP_UNPROCESSABLE = 422;

/** O motivo que o serviço deu para a recusa, em PT-BR, sem a mensagem interna do SDK. */
export function refusalText(error: ApiError): string {
  if (error.status === HTTP_UNPROCESSABLE) {
    return error.problem?.detail ?? error.problem?.title ?? error.message;
  }
  return error.message;
}
