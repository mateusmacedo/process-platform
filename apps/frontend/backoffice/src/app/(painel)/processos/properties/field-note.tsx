import type { ProcessIssue } from '../model/issues';

export interface FieldNoteProps {
  readonly help?: string;
  readonly issue: ProcessIssue;
}

/** A explicação do campo e, embaixo dela, o problema que a validação apontou nele. */
export function FieldNote({ help, issue }: Readonly<FieldNoteProps>) {
  return (
    <>
      {help}
      <div className="invalid-feedback d-block">{issue.message}</div>
    </>
  );
}
