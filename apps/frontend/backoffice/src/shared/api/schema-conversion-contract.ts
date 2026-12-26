import type { UnknownRecord } from '@/shared/process/stored-values';

import type { InWorkspace } from './board-routes';

/** O maior texto que a rota de conversão aceita, em caracteres. */
export const SCHEMA_TEXT_LIMIT = 512_000;

/** O texto de um arquivo JSON Schema, para o serviço tirar dele a estrutura de um item de dados. */
export interface SchemaConverting extends InWorkspace {
  readonly schema: string;
}

/** O que não coube na estrutura, com o motivo que o serviço escreveu. */
export interface SchemaOmission {
  readonly code: string;
  /** Onde a parte estava no arquivo, como `itens[].imposto`; vazio na raiz. */
  readonly path: string;
  /** O motivo em PT-BR, pronto para a tela. */
  readonly message: string;
}

export interface SchemaConversion {
  /** A estrutura no formato do documento do processo; quem edita o processo a lê. */
  readonly structure: UnknownRecord;
  /** A raiz do arquivo é uma lista: o item guarda vários valores. */
  readonly collection: boolean;
  /** A descrição da raiz do arquivo, quando ele a traz. */
  readonly description: string | null;
  readonly omissions: readonly SchemaOmission[];
}
