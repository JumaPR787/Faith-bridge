/** Santa en SVG para landing y pantalla de carga. */
export function SantaIllustration({ className = "", talk = false }: { className?: string; talk?: boolean }) {
  return (
    <svg viewBox="0 0 320 380" className={className} role="img" aria-label="Santa Claus saludando">
      <defs>
        <linearGradient id="coat" x1="0" x2="1">
          <stop offset="0" stopColor="#8f1a20" />
          <stop offset=".5" stopColor="#c62d35" />
          <stop offset="1" stopColor="#8f1a20" />
        </linearGradient>
      </defs>
      <ellipse cx="160" cy="366" rx="120" ry="12" fill="rgba(0,0,0,.3)" />
      <path d="M40 366C28 290 56 230 100 214H220C264 230 292 290 280 366Z" fill="url(#coat)" />
      <rect x="38" y="338" width="244" height="28" rx="14" fill="#fff" />
      <rect x="148" y="214" width="24" height="140" rx="10" fill="#fff" />
      <rect x="42" y="288" width="236" height="26" fill="#1c1210" />
      <rect x="136" y="282" width="48" height="38" rx="7" fill="#d4a82f" />
      <rect x="146" y="291" width="28" height="20" rx="4" fill="#1c1210" />
      <g style={{ transformOrigin: "250px 300px", animation: "wave 1.6s ease-in-out infinite" }}>
        <ellipse cx="272" cy="262" rx="24" ry="56" fill="#a81f26" transform="rotate(-28 272 262)" />
        <circle cx="300" cy="208" r="21" fill="#fff" />
      </g>
      <ellipse cx="160" cy="130" rx="62" ry="68" fill="#f2c6a0" />
      <circle cx="116" cy="148" r="14" fill="rgba(255,120,120,.35)" />
      <circle cx="204" cy="148" r="14" fill="rgba(255,120,120,.35)" />
      <ellipse cx="160" cy="170" rx="14" ry={talk ? 14 : 6} fill="#6e1a1f">
        {talk && <animate attributeName="ry" values="5;16;7;14;5" dur=".7s" repeatCount="indefinite" />}
      </ellipse>
      <path d="M92 126C70 200 104 262 160 266C216 262 250 200 228 126C210 166 186 172 160 168C134 172 110 166 92 126Z" fill="#fff" />
      <ellipse cx="132" cy="154" rx="30" ry="14" fill="#fff" transform="rotate(-16 132 154)" />
      <ellipse cx="188" cy="154" rx="30" ry="14" fill="#fff" transform="rotate(16 188 154)" />
      <ellipse cx="160" cy="138" rx="14" ry="12" fill="#e8a283" />
      <ellipse cx="136" cy="112" rx="6" ry="8" fill="#2b1b14" />
      <ellipse cx="184" cy="112" rx="6" ry="8" fill="#2b1b14" />
      <ellipse cx="136" cy="96" rx="20" ry="7" fill="#fff" transform="rotate(-8 136 96)" />
      <ellipse cx="184" cy="96" rx="20" ry="7" fill="#fff" transform="rotate(8 184 96)" />
      <path d="M84 80C76 10 130 -10 190 8C232 18 252 44 248 78L232 82Z" fill="#c62d35" />
      <rect x="76" y="70" width="168" height="36" rx="18" fill="#fff" />
      <circle cx="252" cy="70" r="20" fill="#fff" />
      <style>{`@keyframes wave{0%,100%{transform:rotate(-8deg)}50%{transform:rotate(14deg)}}`}</style>
    </svg>
  );
}
