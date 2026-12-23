import { type FieldCheck, NOT_CHECKED_HERE } from './field-check';

export interface NotCheckedNoticeProps {
  /** O campo, com ou sem conferência por API. */
  readonly field: { readonly check?: FieldCheck };
}

/** Nas telas que não conferem na API, diz isso junto do campo que a pede. */
export function NotCheckedNotice({ field }: Readonly<NotCheckedNoticeProps>) {
  return field.check === undefined ? null : (
    <p className="small text-body-secondary mb-0">{NOT_CHECKED_HERE}</p>
  );
}
