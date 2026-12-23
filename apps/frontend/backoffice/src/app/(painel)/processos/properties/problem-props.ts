export interface ProblemPropsParams {
  readonly controlId: string;
  /** Texto do problema; sem ele, o controle está certo. */
  readonly message: string | undefined;
}

export interface ProblemProps {
  readonly invalid?: true;
  readonly feedbackInvalid?: string;
  readonly 'aria-invalid'?: true;
  readonly 'aria-describedby'?: string;
}

/**
 * O problema de um controle do CoreUI, na tela e para o leitor de tela.
 *
 * NOTE: o CoreUI dá à mensagem o id que está no `aria-describedby` do controle.
 */
export function problemProps({
  controlId,
  message,
}: ProblemPropsParams): ProblemProps {
  if (message === undefined) {
    return {};
  }
  return {
    invalid: true,
    feedbackInvalid: message,
    'aria-invalid': true,
    'aria-describedby': `${controlId}-problem`,
  };
}
