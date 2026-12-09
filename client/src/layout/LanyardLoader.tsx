/**
 * Three AET lanyards that bob on their straps while a page loads. The artwork is decorative: the caller names the
 * loading state in text. The straps start above the drawing, so they read as hanging from the top edge.
 */
const lanyards = [
  { letter: 'A', word: 'Applied', x: 40, top: 62, tone: 'blue' },
  { letter: 'E', word: 'Education', x: 120, top: 46, tone: 'white' },
  { letter: 'T', word: 'Technologies', x: 200, top: 72, tone: 'blue' },
] as const;

const cardWidth = 64;
const cardHeight = 90;

/** One strap band, from above the drawing (y = -40) down to the clip ring. */
function band(
  topLeft: number,
  topRight: number,
  bottomRight: number,
  bottomLeft: number,
  bottom: number,
) {
  return ['M', topLeft, -40, 'H', topRight, 'L', bottomRight, bottom, 'H', bottomLeft, 'Z'].join(
    ' ',
  );
}

export function LanyardLoader() {
  return (
    <svg
      className="lanyard-loader"
      viewBox="0 0 240 176"
      aria-hidden="true"
      focusable="false"
      xmlns="http://www.w3.org/2000/svg"
    >
      {lanyards.map(({ letter, word, x, top, tone }) => (
        <g key={letter} className="lanyard">
          <path
            className="lanyard-strap lanyard-strap-back"
            d={band(x + 16, x + 24, x + 3.5, x - 1.5, top - 14)}
          />
          <path className="lanyard-strap" d={band(x - 24, x - 16, x + 1.5, x - 3.5, top - 14)} />
          <rect className="lanyard-strap" x={x - 5} y={top - 16} width="10" height="4" rx="1.5" />
          <g
            className={`lanyard-card lanyard-card-${tone}`}
            transform={['translate(', x - cardWidth / 2, top, ')'].join(' ')}
          >
            <rect className="lanyard-card-face" width={cardWidth} height={cardHeight} rx="2" />
            <rect className="lanyard-card-slot" x="27" y="4" width="10" height="3" rx="1.5" />
            <path className="lanyard-card-rule" d="M33 10V84M33 54H60" />
            <text className="lanyard-card-letter" x="3" y="85">
              {letter}
            </text>
            <text className="lanyard-card-word" x="60" y="15" textAnchor="end">
              {word}
            </text>
            <text className="lanyard-card-small" x="60" y="50" textAnchor="end">
              Lanyard
            </text>
            <text className="lanyard-card-small" x="60" y="83" textAnchor="end">
              TUM—AET
            </text>
          </g>
          <rect
            className="lanyard-strap"
            x={x - 1.75}
            y={top - 13}
            width="3.5"
            height="19"
            rx="1.5"
          />
        </g>
      ))}
    </svg>
  );
}
