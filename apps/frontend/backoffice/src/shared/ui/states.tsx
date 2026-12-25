'use client';

import { CButton, CPlaceholder, CSpinner } from '@coreui/react';
import type { ReactNode } from 'react';

import { splitSupportCode } from '@/shared/api/support-code';

import { SupportCode } from './support-code';

export interface EmptyStateProps {
  readonly message: string;
  readonly children?: ReactNode;
}

/** Lista ou página sem dados: o texto e, como filhos, a ação ("Nenhuma cotação ainda." com "Nova cotação"). */
export function EmptyState({ message, children }: Readonly<EmptyStateProps>) {
  return (
    <div className="text-center text-body-secondary py-5">
      <p className="mb-2">{message}</p>
      {children}
    </div>
  );
}

export interface ErrorStateProps {
  readonly message?: string;
  readonly detail?: string;
  readonly actionLabel?: string;
  readonly busy?: boolean;
  readonly onRetry: () => void;
}

/**
 * Falha ao carregar, com o motivo e o botão da saída ("Tentar de novo", por padrão). Com `busy`, a nova tentativa está
 * em andamento: o botão fica travado e mostra o spinner. O código do atendimento que vier no fim do motivo ganha uma
 * linha própria, com o botão de copiar.
 */
export function ErrorState({
  message = 'Não foi possível carregar os dados.',
  detail = '',
  actionLabel = 'Tentar de novo',
  busy = false,
  onRetry,
}: Readonly<ErrorStateProps>) {
  const reason = splitSupportCode(detail);
  return (
    <div className="text-center py-5" role="alert">
      <p className="mb-1">{message}</p>
      {reason.text && (
        <p className="small text-body-secondary mb-1">{reason.text}</p>
      )}
      {reason.code && <SupportCode code={reason.code} key={reason.code} />}
      <CButton
        className="mt-2"
        color="primary"
        disabled={busy}
        onClick={onRetry}
        type="button"
        variant="outline"
      >
        {busy && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
        {actionLabel}
      </CButton>
    </div>
  );
}

const PLACEHOLDER_WIDTHS = [12, 10, 11, 8, 9, 7] as const;

export interface LoadingStateProps {
  readonly rows?: number;
  readonly label?: string;
}

/**
 * Carregamento com o placeholder do CoreUI: linhas que piscam no lugar do conteúdo.
 *
 * WHY: o <output> já tem o papel `status` implícito; é inline por padrão, então o `d-block` mantém o bloco da div que
 * ele substitui, e as linhas são <span> em bloco porque o <output> só aceita conteúdo de fraseado.
 */
export function LoadingState({
  rows = 5,
  label = 'Carregando…',
}: Readonly<LoadingStateProps>) {
  return (
    <output aria-busy="true" className="d-block py-2">
      <span className="visually-hidden">{label}</span>
      {Array.from({ length: rows }, (_, index) => (
        <CPlaceholder
          animation="glow"
          aria-hidden="true"
          as="span"
          className="d-block mb-2"
          // biome-ignore lint/suspicious/noArrayIndexKey: as linhas do esqueleto são estáticas e não têm identidade própria
          key={index}
        >
          <CPlaceholder
            xs={PLACEHOLDER_WIDTHS[index % PLACEHOLDER_WIDTHS.length]}
          />
        </CPlaceholder>
      ))}
    </output>
  );
}
