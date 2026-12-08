import type { LinkActivity } from './link-activity';

/** Registro do processo do card no histórico dele. */
export type ProcessActivity =
  | {
      readonly at: string;
      readonly kind: 'process-started';
      readonly name: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-step';
      readonly step: string;
      /** Ramo escolhido, desfecho da aprovação, exceção ou observação do motor. */
      readonly detail?: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-finished';
      readonly name: string;
      readonly outcome?: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-cancelled';
      readonly name: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-removed';
      readonly name: string;
    };

/** Registro do histórico do card, com o que mudou na hora em que mudou (`at`, ISO 8601). */
export type CardActivity =
  | ProcessActivity
  | LinkActivity
  | { readonly at: string; readonly kind: 'created'; readonly lane: string }
  | {
      readonly at: string;
      readonly kind: 'moved';
      readonly from: string;
      readonly to: string;
    }
  | {
      readonly at: string;
      readonly kind: 'renamed';
      readonly from: string;
      readonly to: string;
    }
  | { readonly at: string; readonly kind: 'description' }
  | {
      readonly at: string;
      readonly kind: 'parent';
      readonly from?: string;
      readonly to?: string;
    }
  | {
      readonly at: string;
      readonly kind: 'labels';
      readonly added: readonly string[];
      readonly removed: readonly string[];
    }
  | { readonly at: string; readonly kind: 'due'; readonly to?: string }
  | { readonly at: string; readonly kind: 'due-done'; readonly done: boolean }
  | {
      readonly at: string;
      readonly kind: 'checklist';
      readonly done: number;
      readonly total: number;
    }
  | { readonly at: string; readonly kind: 'archived' }
  | { readonly at: string; readonly kind: 'restored'; readonly lane: string }
  | { readonly at: string; readonly kind: 'duplicated'; readonly from: string }
  | { readonly at: string; readonly kind: 'assignee'; readonly to?: string }
  | { readonly at: string; readonly kind: 'type'; readonly to: string }
  | {
      readonly at: string;
      readonly kind: 'wip-exceeded';
      readonly lane: string;
    }
  | {
      readonly at: string;
      readonly kind: 'attachment';
      readonly added?: string;
      readonly removed?: string;
    };
