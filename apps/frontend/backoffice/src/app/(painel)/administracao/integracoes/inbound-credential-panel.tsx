'use client';

import { CButton } from '@coreui/react';
import type { InboundCreated } from '@/shared/api/inbound-integration-contract';
import {
  endpointUrl,
  INBOUND_BODY_NOTES,
  INBOUND_IDEMPOTENCY_WARNING,
  INBOUND_KIND_WARNINGS,
  RELATIVE_ENDPOINT_NOTE,
  usageExampleText,
} from './inbound-view';

export interface InboundCredentialPanelProps {
  readonly created: InboundCreated;
  /** A origem pública do serviço de integrações, quando a configuração a informa. */
  readonly origin: string | null;
  readonly onDismiss: () => void;
}

/**
 * A credencial de uma integração criada, mostrada uma vez. O segredo vive só no estado da aba: não vai para a URL,
 * para o armazenamento do navegador nem para o log, e some quando a pessoa fecha o painel.
 */
export function InboundCredentialPanel({
  created,
  origin,
  onDismiss,
}: Readonly<InboundCredentialPanelProps>) {
  const { integration, clientSecret, tokenUrl } = created;
  const endpoint = endpointUrl({ origin, eventsPath: integration.eventsPath });
  return (
    <section aria-labelledby="inbound-credential-title" className="card mb-3">
      <div className="card-body">
        <h2 className="h5" id="inbound-credential-title">
          Credencial de &quot;{integration.name}&quot;
        </h2>
        <div className="alert alert-warning" role="alert">
          O segredo só aparece agora. Se perdê-lo, revogue esta integração e
          crie outra.
        </div>
        <dl className="row mb-3">
          <dt className="col-sm-3">Endereço de envio</dt>
          <dd className="col-sm-9">
            {endpoint === null ? (
              <>
                <code>{integration.eventsPath}</code>
                <p className="form-text mb-0">{RELATIVE_ENDPOINT_NOTE}</p>
              </>
            ) : (
              <code>{endpoint}</code>
            )}
          </dd>
          <dt className="col-sm-3">clientId</dt>
          <dd className="col-sm-9">
            <code>{integration.clientId}</code>
          </dd>
          <dt className="col-sm-3">clientSecret</dt>
          <dd className="col-sm-9">
            {clientSecret === null ? (
              <span>Não veio nesta resposta.</span>
            ) : (
              <code>{clientSecret}</code>
            )}
          </dd>
          <dt className="col-sm-3">Escopo</dt>
          <dd className="col-sm-9">
            <code>{integration.scope}</code>
          </dd>
          <dt className="col-sm-3">Endereço do token</dt>
          <dd className="col-sm-9">
            {tokenUrl === null ? <span>—</span> : <code>{tokenUrl}</code>}
          </dd>
        </dl>
        <p className="mb-2">{INBOUND_KIND_WARNINGS[integration.kind]}</p>
        <p className="mb-2">{INBOUND_BODY_NOTES[integration.kind]}</p>
        <p className="mb-2">{INBOUND_IDEMPOTENCY_WARNING}</p>
        <h3 className="h6 mt-3">Como usar</h3>
        <pre className="bg-body-tertiary p-3 rounded small">
          <code>
            {usageExampleText({
              endpoint,
              tokenUrl,
              kind: integration.kind,
            })}
          </code>
        </pre>
        <CButton
          color="secondary"
          onClick={onDismiss}
          type="button"
          variant="outline"
        >
          Entendi, fechar
        </CButton>
      </div>
    </section>
  );
}
