import type { CSSProperties } from 'react';

const assets = import.meta.glob<string>('./*.svg', {
  query: '?url',
  import: 'default',
  eager: true,
});

export function Icon({ name }: { name: string }) {
  const asset = assets[`./${name}.svg`];
  if (!asset) return null;
  return (
    <span
      aria-hidden="true"
      className="icon"
      style={{ '--icon-image': `url(${asset})` } as CSSProperties}
    />
  );
}
