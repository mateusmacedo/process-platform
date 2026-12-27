import type { UnknownRecord } from '@/shared/process/stored-values';

import type { ApiResult } from './api-result';
import type { OnProcess } from './process-params';

/** O maior arquivo de contrato que a rota lê, em bytes. */
export const CONTRACT_FILE_LIMIT = 2 * 1024 * 1024;

export type ContractKind = 'contract' | 'json-example';

/** O texto de um arquivo, para o serviço listar as operações ou propor as definições das escolhidas. */
export interface ContractReadingRequest extends OnProcess {
  readonly fileName: string;
  readonly content: string;
  readonly kind: ContractKind;
  /** Sem elas, a resposta é a lista do que o arquivo tem. */
  readonly operations?: readonly string[];
}

export interface ReadSource {
  readonly format: string;
  readonly title: string;
  readonly version: string | null;
}

export interface ListedOperation {
  readonly sourceKey: string;
  readonly name: string;
  readonly transport: string;
  readonly summary: string;
  /** Por que a operação não pode ser importada; `null` quando pode. */
  readonly refusal: string | null;
}

export interface ReadNotice {
  readonly code: string;
  /** Vazio para o arquivo inteiro; senão começa pela operação. */
  readonly path: string;
  readonly message: string;
}

export interface ContractReading {
  readonly source: ReadSource;
  readonly operations: readonly ListedOperation[];
  /** A proposta no formato do documento; `null` na resposta que só lista. */
  readonly declarations: UnknownRecord | null;
  readonly notices: readonly ReadNotice[];
}

export interface ContractFile {
  readonly fileName: string;
  readonly content: string;
  readonly kind: ContractKind;
}

export interface ContractReadingQuery extends ContractFile {
  readonly operations?: readonly string[];
}

/** A leitura de um contrato para o processo aberto no editor. */
export type ContractReader = (
  query: ContractReadingQuery,
) => Promise<ApiResult<ContractReading>>;
