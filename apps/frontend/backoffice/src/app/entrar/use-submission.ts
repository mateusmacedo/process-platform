'use client';

import { type SyntheticEvent, useState } from 'react';

import type { ApiError, ApiResult } from '@/shared/api/api-result';
import { signInErrorMessage } from '@/shared/api/sign-in-errors';

import type { FormFailure } from './form-error';

export interface Submission<T> {
  /** O evento do formulário ou do botão que enviou. */
  readonly event: SyntheticEvent;
  /** Por que o que foi digitado não pode ser enviado, ou `null`. */
  readonly problem?: () => string | null;
  readonly send: () => Promise<ApiResult<T>>;
  readonly onSuccess: (value: T) => void;
  /** O que a tela diz da falha; sem isto, o texto do `code`. */
  readonly failureOf?: (error: ApiError) => FormFailure;
  /** Depois de uma recusa do servidor, para apagar o que não fica na tela. */
  readonly onRefusal?: () => void;
}

export interface SubmissionState {
  readonly sending: boolean;
  readonly failure: FormFailure | null;
  readonly clear: () => void;
  readonly submit: <T>(submission: Submission<T>) => void;
}

function refusalOf(error: ApiError): FormFailure {
  return { message: signInErrorMessage(error) };
}

/** O envio de um formulário: um por vez, com o estado e a recusa. */
export function useSubmission(): SubmissionState {
  const [sending, setSending] = useState(false);
  const [failure, setFailure] = useState<FormFailure | null>(null);

  async function run<T>(submission: Submission<T>): Promise<void> {
    setSending(true);
    setFailure(null);
    const result = await submission.send();
    if (result.ok) {
      submission.onSuccess(result.value);
      return;
    }
    setSending(false);
    const failureOf = submission.failureOf ?? refusalOf;
    setFailure(failureOf(result.error));
    submission.onRefusal?.();
  }

  return {
    sending,
    failure,
    clear: () => {
      setSending(false);
      setFailure(null);
    },
    submit: (submission) => {
      submission.event.preventDefault();
      if (sending) {
        return;
      }
      const problem = submission.problem?.() ?? null;
      if (problem !== null) {
        setFailure({ message: problem });
        return;
      }
      void run(submission);
    },
  };
}
