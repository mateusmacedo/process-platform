export interface ErrorEventFields {
  readonly errorName: string;
  readonly digest?: string;
}

export interface ClientErrorEvent extends ErrorEventFields {
  readonly kind: 'screen_error' | 'script_error';
  readonly route: string;
}

export interface ClientRequestFailedEvent {
  readonly kind: 'request_failed';
  readonly route: string;
  readonly method: string;
  readonly apiRoute: string;
  readonly reason: 'network' | 'timeout';
  readonly durationMs: number;
}

/** As intenções com formulário cujo abandono é contado; a lista é repetida no BFF. */
export type ClientAction =
  | 'create_process'
  | 'publish_version'
  | 'create_connection'
  | 'create_partner'
  | 'start_run'
  | 'decide_task'
  | 'resolve_incident'
  | 'invite_person'
  | 'create_workspace'
  | 'create_role'
  | 'create_card'
  | 'verify_rule';

export type AbandonReason = 'closed' | 'navigated' | 'unloaded' | 'failed';

export type WebVitalName = 'LCP' | 'INP' | 'CLS';

/** O que o navegador mede; não vira linha de log no BFF, só medida. */
export type ClientMeasure =
  | {
      readonly kind: 'simulation_verified';
      readonly route: string;
      readonly durationMs: number;
      readonly boundary: 'matched' | 'diverged';
      readonly origin: 'assisted' | 'manual';
    }
  | {
      readonly kind: 'web_vital';
      readonly route: string;
      readonly name: WebVitalName;
      readonly value: number;
    }
  | {
      readonly kind: 'screen_ready';
      readonly route: string;
      readonly durationMs: number;
    }
  | {
      readonly kind: 'action_abandoned';
      readonly route: string;
      readonly action: ClientAction;
      readonly reason: AbandonReason;
      readonly durationMs: number;
    };

export type ClientFailure = ClientErrorEvent | ClientRequestFailedEvent;
