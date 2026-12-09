import type { ProcessApi } from '@/shared/api/process-api';
import type { ValidationIssue } from '@/shared/api/process-contract';
import {
  PROCESS_ERROR_MESSAGES,
  processErrorCode,
  processErrorMessage,
} from '@/shared/api/process-errors';
import type { ApiDraftStore } from './api-draft-store';
import type { CallableSource } from './callable-processes';

/** O que o editor entrega para publicar: o documento como está na tela. */
export interface PublishRequest {
  readonly documentText: string;
}

export interface Published {
  readonly kind: 'published';
  /** Número da versão que acabou de ser publicada. */
  readonly version: number;
}

export interface PublishRefused {
  readonly kind: 'refused';
  /** Motivo em PT-BR, pronto para a tela. */
  readonly message: string;
  /** Os problemas do desenho, quando o serviço recusou o grafo (`422 invalid_graph`); a tela os põe nos blocos. */
  readonly issues?: readonly ValidationIssue[];
}

/** A versão não foi gravada: o servidor não respondeu ou a gravação do rascunho falhou. */
export interface PublishFailed {
  readonly kind: 'failed';
}

export type PublishOutcome = Published | PublishRefused | PublishFailed;

/** A chave da intenção de publicar uma revisão: a mesma em cada nova tentativa sobre a mesma revisão. */
export type PublishKeys = (revisionId: string) => string;

export function createPublishKeys(): PublishKeys {
  const keys = new Map<string, string>();
  return (revisionId) => {
    const known = keys.get(revisionId);
    if (known !== undefined) {
      return known;
    }
    const created = crypto.randomUUID();
    keys.set(revisionId, created);
    return created;
  };
}

export interface PublishDraftParams extends PublishRequest {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly processId: string;
  readonly store: ApiDraftStore;
  readonly keys: PublishKeys;
}

const REFUSED_CODES: ReadonlySet<string> = new Set([
  'revision_already_published',
  'precondition_failed',
  'precondition_required',
  'forbidden',
]);

/**
 * Publica o documento como a versão seguinte do processo: grava o rascunho, quando a tela tem algo que ele não tem, e
 * pede ao serviço a versão da revisão gravada. O desenho não é validado aqui: quem recusa o grafo inválido é o serviço,
 * que devolve os problemas dele.
 * A falha ao gravar o rascunho já virou estado na tela do rascunho; a publicação só diz que a versão não saiu.
 */
export async function publishDraft(
  params: PublishDraftParams,
): Promise<PublishOutcome> {
  const { api, workspaceId, processId, store, documentText, keys } = params;
  try {
    if (!store.isSaved(documentText)) {
      await store.save(documentText);
    }
  } catch {
    return { kind: 'failed' };
  }
  const revisionId = store.revisionId();
  const result = await api.publishVersion({
    workspaceId,
    processId,
    revisionId,
    idempotencyKey: keys(revisionId),
  });
  if (!result.ok) {
    const code = processErrorCode(result.error);
    if (code !== undefined && REFUSED_CODES.has(code)) {
      return { kind: 'refused', message: processErrorMessage(result.error) };
    }
    return { kind: 'failed' };
  }
  if (result.value.kind === 'invalid-graph') {
    return {
      kind: 'refused',
      message: PROCESS_ERROR_MESSAGES.invalid_graph,
      issues: result.value.issues,
    };
  }
  return { kind: 'published', version: result.value.version.number };
}

/** A última versão publicada do processo aberto: o número e o desenho como o editor o grava. */
export interface LatestVersion {
  readonly version: number;
  /** O id da revisão do rascunho que virou esta versão. */
  readonly sourceRevision: string;
  readonly documentText: string;
}

/** O que a tela do catálogo entrega ao editor para publicar o processo aberto e mostrar as versões dele. */
export interface EditorPublication {
  /** Última versão publicada do processo aberto; `undefined` enquanto não há nenhuma. */
  readonly latest: LatestVersion | undefined;
  readonly versionCount: number;
  readonly publish: (request: PublishRequest) => Promise<PublishOutcome>;
  readonly onShowVersions: () => void;
  /** A pessoa tem `processes:publish` no espaço ativo; sem ela, o botão "Publicar versão" não aparece. */
  readonly canPublish: boolean;
  /** Os outros processos com versão publicada, que um subprocesso pode chamar. */
  readonly callable?: CallableSource;
}

export interface PublishBlockerParams {
  /** Erros do processo inteiro, na última validação. */
  readonly errors: number;
  /** A validação do desenho atual ainda não voltou. */
  readonly validating: boolean;
  /** Texto do documento como está na tela. */
  readonly text: string;
  readonly latest: LatestVersion | undefined;
}

/** Por que o processo não pode ser publicado agora, em PT-BR; `null` quando pode. */
export function publishBlocker(params: PublishBlockerParams): string | null {
  const { errors, validating, text, latest } = params;
  if (validating) {
    return 'Validando o processo…';
  }
  if (errors === 1) {
    return 'Corrija o erro do processo para publicar.';
  }
  if (errors > 1) {
    return `Corrija os ${errors} erros do processo para publicar.`;
  }
  if (latest?.documentText === text) {
    return `Não há alterações desde a versão ${latest.version}.`;
  }
  return null;
}
