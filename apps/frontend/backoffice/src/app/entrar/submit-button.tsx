import { CButton, CSpinner } from '@coreui/react';

export interface SubmitButtonProps {
  readonly label: string;
  readonly sendingLabel: string;
  readonly sending: boolean;
}

export function SubmitButton({
  label,
  sendingLabel,
  sending,
}: Readonly<SubmitButtonProps>) {
  return (
    <CButton className="w-100" color="primary" disabled={sending} type="submit">
      {sending && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
      {sending ? sendingLabel : label}
    </CButton>
  );
}
