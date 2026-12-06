/* Ilustraciones propias (SVG) para las tarjetas del formulario de combos. */
const P1 = "#6a1b9a";
const P2 = "#b46be0";
const P3 = "#e9d3f8";

export function ArteCarpa() {
  return (
    <svg viewBox="0 0 160 130" aria-hidden="true">
      {/* piso */}
      <ellipse cx="80" cy="116" rx="68" ry="6" fill={P3} />
      {/* techo */}
      <path d="M26 56Q80 -4 134 56Z" fill="#fff" stroke={P1} strokeWidth="3" strokeLinejoin="round" />
      <path d="M26 56q9 8 18 0q9 8 18 0q9 8 18 0q9 8 18 0q9 8 18 0q9 8 18 0" fill="#fff" stroke={P1} strokeWidth="2.5" />
      <circle cx="80" cy="14" r="4" fill={P1} />
      {/* postes */}
      <path d="M40 60v54M120 60v54" stroke={P1} strokeWidth="4" strokeLinecap="round" />
      {/* cortinas recogidas */}
      <path d="M40 60c16 6 20 20 12 32c6 8 4 16 2 22H40z" fill={P2} stroke={P1} strokeWidth="2" />
      <path d="M120 60c-16 6-20 20-12 32c-6 8-4 16-2 22H120z" fill={P2} stroke={P1} strokeWidth="2" />
      <path d="M44 92h8M108 92h8" stroke={P1} strokeWidth="4" strokeLinecap="round" />
      {/* mesa con flores */}
      <path d="M66 114v-14h28v14z" fill="#fff" stroke={P1} strokeWidth="2.5" />
      <circle cx="74" cy="94" r="5" fill={P2} />
      <circle cx="86" cy="94" r="5" fill={P1} />
      <circle cx="80" cy="88" r="5" fill={P2} />
      {/* macetas con plantas */}
      <path d="M10 114l3-16h16l3 16z" fill={P1} />
      <path d="M128 114l3-16h16l3 16z" fill={P1} />
      <path d="M21 98c-10-4-12-16-8-24c8 2 12 12 8 24zM21 98c6-6 14-8 18-4c-2 8-10 10-18 4z" fill="#58a56a" />
      <path d="M139 98c-10-4-12-16-8-24c8 2 12 12 8 24zM139 98c6-6 14-8 18-4c-2 8-10 10-18 4z" fill="#58a56a" />
      <circle cx="21" cy="72" r="4" fill={P2} />
      <circle cx="139" cy="72" r="4" fill={P2} />
    </svg>
  );
}

export function ArteLista() {
  return (
    <svg viewBox="0 0 160 160" aria-hidden="true">
      <rect x="38" y="24" width="84" height="116" rx="12" fill="#fff" stroke={P1} strokeWidth="4" />
      <rect x="62" y="14" width="36" height="20" rx="8" fill={P1} />
      {[56, 80, 104].map((y) => (
        <g key={y}>
          <path d={`M50 ${y}l6 6 11-13`} fill="none" stroke={P1} strokeWidth="4" strokeLinecap="round" strokeLinejoin="round" />
          <rect x="76" y={y - 6} width="36" height="6" rx="3" fill={P2} />
          <rect x="76" y={y + 4} width="26" height="5" rx="2.5" fill={P3} />
        </g>
      ))}
      <circle cx="112" cy="120" r="20" fill={P1} />
      <path d="M102 120l7 7 13-15" fill="none" stroke="#fff" strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function ArteCalendario() {
  return (
    <svg viewBox="0 0 160 130" aria-hidden="true">
      <rect x="30" y="26" width="92" height="86" rx="12" fill="#fff" stroke={P1} strokeWidth="4" />
      <rect x="30" y="26" width="92" height="22" rx="12" fill={P1} />
      <rect x="50" y="14" width="8" height="22" rx="4" fill={P2} />
      <rect x="94" y="14" width="8" height="22" rx="4" fill={P2} />
      {[60, 80].map((y) => [44, 64, 84].map((x) => <rect key={`${x}${y}`} x={x} y={y} width="12" height="10" rx="3" fill={P3} />))}
      <circle cx="116" cy="98" r="20" fill="#2e9e6a" />
      <path d="M106 98l7 7 13-15" fill="none" stroke="#fff" strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}
