import type { SVGProps } from 'react';

/** Lanyard's own icons from the SVG sprite that build.mjs puts at the start of every page (assets/icons/*.svg). */
export function Icon({ name, size, className, ...rest }: { name: string; size?: 'sm' | 'lg' } & SVGProps<SVGSVGElement>) {
  return (
    <svg className={['icon', size && `icon--${size}`, className].filter(Boolean).join(' ')} aria-hidden="true" {...rest}>
      <use href={`#i-${name}`} />
    </svg>
  );
}
