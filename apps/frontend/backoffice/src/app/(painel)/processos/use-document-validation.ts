import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import type { ApiResult } from '@/shared/api/api-result';
import type {
  ProcessDocumentPayload,
  ValidationIssue,
  ValidationResult,
} from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';

import { payloadOfText } from './document-payload';

/** Pede ao serviço os problemas do desenho em edição; o editor não sabe de rota nem de processo. */
export type DocumentValidator = (
  document: ProcessDocumentPayload,
) => Promise<ApiResult<ValidationResult>>;

/** Espera depois da última edição antes de pedir a validação, para digitar não gerar um pedido por tecla. */
export const VALIDATION_DELAY_MS = 400;

/**
 * `off` sem validador (o editor avulso); `validating` com um pedido a caminho para o texto atual; `ready` com a
 * resposta do texto atual; `failed` quando o pedido não voltou, e o resultado anterior segue valendo.
 */
export type ValidationStatus = 'off' | 'validating' | 'ready' | 'failed';

export interface DocumentValidation {
  readonly status: ValidationStatus;
  /** A última resposta recebida, que pode ser de um texto anterior enquanto o pedido novo não volta. */
  readonly result: ValidationResult | null;
  /** O motivo em PT-BR da última falha; `null` quando não falhou. */
  readonly failure: string | null;
  readonly retry: () => void;
  /** Põe como problemas do desenho os que o serviço devolveu ao recusar a publicação dele. */
  readonly adopt: (adoption: IssuesAdoption) => void;
}

/** Os problemas que o serviço achou no desenho de `text`, fora de uma validação. */
export interface IssuesAdoption {
  /** O texto do desenho que foi enviado; se a tela já mudou, os problemas não valem mais. */
  readonly text: string;
  readonly issues: readonly ValidationIssue[];
}

/** O que o editor mostra e confere da validação: o estado, a falha e quantos erros impedem publicar o processo. */
export interface EditorValidation
  extends Pick<DocumentValidation, 'status' | 'failure' | 'retry' | 'adopt'> {
  readonly errors: number;
}

export interface UseDocumentValidationParams {
  /** O documento do editor no formato gravado; só muda quando o desenho muda, e não com a seleção. */
  readonly text: string;
  readonly validator: DocumentValidator | undefined;
  readonly delayMs?: number;
}

interface Reading {
  readonly status: ValidationStatus;
  readonly result: ValidationResult | null;
  readonly failure: string | null;
}

/**
 * Valida o desenho pelo serviço a cada edição, depois de uma espera curta. A primeira validação e a nova tentativa
 * saem na hora. Uma resposta que chega depois de o texto mudar é descartada, e a falha de rede não trava a edição.
 * NOTE: a função do validador é lida de uma referência, e trocá-la não revalida; só o texto e a nova tentativa revalidam.
 */
export function useDocumentValidation(
  params: UseDocumentValidationParams,
): DocumentValidation {
  const { text, validator, delayMs = VALIDATION_DELAY_MS } = params;
  const [reading, setReading] = useState<Reading>({
    status: validator === undefined ? 'off' : 'validating',
    result: null,
    failure: null,
  });
  const [attempt, setAttempt] = useState(0);
  const immediate = useRef(true);
  const latestValidator = useRef(validator);
  const latestText = useRef(text);
  const enabled = validator !== undefined;
  const request = useMemo(
    () => ({ text, enabled, attempt }),
    [text, enabled, attempt],
  );

  useEffect(() => {
    latestValidator.current = validator;
  }, [validator]);
  useEffect(() => {
    latestText.current = text;
  }, [text]);

  useEffect(() => {
    const payload = payloadOfText(request.text);
    const validate = latestValidator.current;
    if (!request.enabled || validate === undefined || payload === null) {
      return;
    }
    let current = true;
    const wait = immediate.current ? 0 : delayMs;
    immediate.current = false;
    setReading((before) => ({ ...before, status: 'validating' }));
    const timer = setTimeout(() => {
      void validate(payload).then((outcome) => {
        if (!current) {
          return;
        }
        setReading((before) =>
          outcome.ok
            ? { status: 'ready', result: outcome.value, failure: null }
            : {
                ...before,
                status: 'failed',
                failure: processErrorMessage(outcome.error),
              },
        );
      });
    }, wait);
    return () => {
      current = false;
      clearTimeout(timer);
    };
  }, [request, delayMs]);

  const retry = useCallback(() => {
    immediate.current = true;
    setAttempt((value) => value + 1);
  }, []);

  const adopt = useCallback((adoption: IssuesAdoption) => {
    if (adoption.text !== latestText.current) {
      return;
    }
    setReading((before) => ({
      status: 'ready',
      result: {
        issues: adoption.issues,
        levels: before.status === 'ready' ? (before.result?.levels ?? []) : [],
      },
      failure: null,
    }));
  }, []);

  return { ...reading, retry, adopt };
}
