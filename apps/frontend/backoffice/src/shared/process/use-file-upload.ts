import { useEffect, useRef, useState } from 'react';
import type { FieldInputValue } from './fields';
import { fileRefusal } from './file-choice';
import type { FileRules } from './file-reference';
import type { FileAttempt, FileSender } from './file-sender';

export type UploadStatus =
  | { readonly kind: 'idle' }
  | { readonly kind: 'sending'; readonly name: string }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly attempt?: FileAttempt;
    };

export interface UseFileUploadParams {
  readonly fieldId: string;
  readonly rules: FileRules;
  readonly send: FileSender;
  readonly onChange: (value: FieldInputValue) => void;
  /** Avisa que há um envio em curso neste campo, para a decisão esperar. */
  readonly onPendingChange?: (pending: boolean) => void;
}

export interface FileUpload {
  readonly status: UploadStatus;
  /** Por que a última escolha foi recusada; o que já estava enviado continua. */
  readonly refusal: string | undefined;
  readonly choose: (file: File) => Promise<void>;
  readonly retry: () => Promise<void>;
  readonly remove: () => void;
}

const IDLE: UploadStatus = { kind: 'idle' };

/**
 * O envio do arquivo de um campo: cada escolha tem a própria chave, repetida na nova tentativa, e a resposta de uma
 * escolha já trocada ou tirada é descartada.
 *
 * WHY: a saída do campo da tela conta como troca. O campo que some pela regra de exibição não pode segurar a decisão, e
 * a resposta atrasada dele não grava nada nem solta o envio de quem o substituiu.
 */
export function useFileUpload(params: UseFileUploadParams): FileUpload {
  const { fieldId, rules, send, onChange } = params;
  const [status, setStatus] = useState<UploadStatus>(IDLE);
  const [refusal, setRefusal] = useState<string | undefined>();
  const current = useRef(0);
  const pending = useRef(params.onPendingChange);
  pending.current = params.onPendingChange;

  useEffect(
    () => () => {
      current.current += 1;
      pending.current?.(false);
    },
    [],
  );

  function supersede(): number {
    current.current += 1;
    pending.current?.(false);
    onChange('');
    return current.current;
  }

  async function deliver(attempt: FileAttempt, turn: number) {
    setStatus({ kind: 'sending', name: attempt.file.name });
    pending.current?.(true);
    const sent = await send(attempt);
    if (turn !== current.current) {
      return;
    }
    pending.current?.(false);
    if (sent.ok) {
      setStatus(IDLE);
      onChange(sent.reference);
      return;
    }
    setStatus({
      kind: 'failed',
      message: sent.message,
      ...(sent.retry ? { attempt } : {}),
    });
  }

  async function choose(file: File) {
    const refused = fileRefusal({ file, rules });
    setRefusal(refused);
    if (refused !== undefined) {
      return;
    }
    const turn = supersede();
    await deliver({ fieldId, file, key: crypto.randomUUID() }, turn);
  }

  async function retry() {
    setRefusal(undefined);
    if (status.kind === 'failed' && status.attempt !== undefined) {
      await deliver(status.attempt, current.current);
    }
  }

  function remove() {
    supersede();
    setRefusal(undefined);
    setStatus(IDLE);
  }

  return { status, refusal, choose, retry, remove };
}
