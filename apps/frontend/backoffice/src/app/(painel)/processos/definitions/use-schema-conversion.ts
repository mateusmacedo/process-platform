import { useRef, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import {
  API_ERROR_MESSAGES,
  type ApiError,
  type ApiResult,
  failed,
} from '@/shared/api/api-result';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { processErrorMessage } from '@/shared/api/process-errors';
import type {
  SchemaConversion,
  SchemaOmission,
} from '@/shared/api/schema-conversion-contract';

import type { ItemStructure } from '../model/declarations';
import { readItemStructure } from '../model/item-structure-reading';
import { readSchemaFile } from './schema-file';

/** O que o arquivo deu, pronto para a prévia. */
export interface ConvertedSchema {
  readonly structure: ItemStructure;
  readonly collection: boolean;
  readonly description: string | null;
  readonly omissions: readonly SchemaOmission[];
}

/** O arquivo não serve, ou a pessoa não pode; tentar de novo com ele não adianta. */
export interface RefusedConversion {
  readonly status: 'refused';
  readonly message: string;
}

/** O serviço não respondeu; o texto fica guardado para a nova tentativa. */
export interface FailedConversion {
  readonly status: 'failed';
  readonly message: string;
  readonly schema: string;
}

export interface ReadyConversion {
  readonly status: 'ready';
  readonly converted: ConvertedSchema;
}

export type ConversionState =
  | { readonly status: 'idle' }
  | { readonly status: 'reading' }
  | RefusedConversion
  | FailedConversion
  | ReadyConversion;

const RETRYABLE: ReadonlySet<ApiError['kind']> = new Set([
  'network',
  'timeout',
  'server',
]);

const PAYLOAD_TOO_LARGE = 413;

/** WHY: na recusa do arquivo, quem sabe o motivo é o serviço; o texto fixo do `code` não diria o que há de errado. */
function refusalMessage(error: ApiError): string {
  if (error.status === PAYLOAD_TOO_LARGE) {
    return 'O arquivo é grande demais para enviar. Escolha um arquivo menor.';
  }
  const reason = error.problem?.title;
  return error.kind === 'invalid' && reason !== undefined
    ? reason
    : processErrorMessage(error);
}

function convertedOf(conversion: SchemaConversion): ConvertedSchema | null {
  const tally = { count: 0 };
  const structure = readItemStructure(conversion.structure, tally);
  if (structure === undefined || tally.count > 0) {
    return null;
  }
  const { collection, description, omissions } = conversion;
  return { structure, collection, description, omissions };
}

interface AnswerParams {
  readonly result: ApiResult<SchemaConversion>;
  readonly schema: string;
}

interface Attempt {
  /** O número da escolha de arquivo que pediu a conversão. */
  readonly attempt: number;
}

interface Sending extends Attempt {
  readonly schema: string;
}

interface Finishing extends Attempt {
  readonly next: ConversionState;
}

function answered({ result, schema }: AnswerParams): ConversionState {
  if (!result.ok) {
    const { error } = result;
    const message = refusalMessage(error);
    return RETRYABLE.has(error.kind)
      ? { status: 'failed', message, schema }
      : { status: 'refused', message };
  }
  const converted = convertedOf(result.value);
  return converted === null
    ? { status: 'refused', message: API_ERROR_MESSAGES.unexpected }
    : { status: 'ready', converted };
}

/**
 * A conversão de um arquivo JSON Schema pelo serviço, do arquivo escolhido até a prévia.
 *
 * WHY: a pessoa pode escolher outro arquivo antes de a resposta chegar; só a última escolha muda a tela.
 */
export function useSchemaConversion() {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const { processes } = usePanelApi();
  const [state, setState] = useState<ConversionState>({ status: 'idle' });
  const latest = useRef(0);

  function begin(): number {
    latest.current += 1;
    setState({ status: 'reading' });
    return latest.current;
  }

  function finish({ attempt, next }: Finishing) {
    if (attempt === latest.current) {
      setState(next);
    }
  }

  async function send({ attempt, schema }: Sending) {
    const result =
      workspaceId === undefined
        ? failed({ kind: 'not-found' })
        : await processes.convertSchema({ workspaceId, schema });
    finish({ attempt, next: answered({ result, schema }) });
  }

  async function convertFile(file: File) {
    const attempt = begin();
    const read = await readSchemaFile(file);
    if (!read.ok) {
      const { message } = read;
      finish({ attempt, next: { status: 'refused', message } });
      return;
    }
    if (attempt === latest.current) {
      await send({ attempt, schema: read.text });
    }
  }

  async function retry(schema: string) {
    await send({ attempt: begin(), schema });
  }

  return { state, convertFile, retry };
}
