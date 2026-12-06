import type { BaseServiceSchema } from '../shared/service-project.js';

export interface ServiceJavaGeneratorSchema extends BaseServiceSchema {
  basePackage?: string;
  skipGradle?: boolean;
  service?: string;
  streamParam?: string;
}
