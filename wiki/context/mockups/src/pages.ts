import type { ComponentType } from 'react';
import type { Frame } from './shell';

/** What a page module exports as `meta`. */
export interface PageMeta extends Frame {
  title: string;
  description?: string;
}
export interface PageDef extends PageMeta {
  /** Output file, derived from the module name by build.mjs. */
  file: string;
  Component: ComponentType;
}
