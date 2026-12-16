type Artwork = 'profile' | 'search' | 'apply' | 'verify' | 'post' | 'hire';

function Profile() {
  return (
    <>
      <circle cx="0" cy="-7" r="7" fill="#ffca71" />
      <path d="M-13 11a13 12 0 0 1 26 0Z" fill="#4c89d8" />
    </>
  );
}

function Check() {
  return (
    <g className="guide-seal">
      <circle cx="88" cy="68" r="19" fill="#087c69" stroke="white" strokeWidth="3" />
      <path className="guide-check" pathLength="1" d="m79 68 6 6 12-13" stroke="white" strokeWidth="4" />
    </g>
  );
}

function Illustration({ art }: { art: Artwork }) {
  switch (art) {
    case 'profile':
    case 'post':
      return (
        <>
          <g transform="rotate(-7 57 49)">
            <rect x="28" y="13" width="58" height="72" rx="7" fill="#598ed3" />
            <rect x="33" y="10" width="58" height="72" rx="7" fill="white" />
            {art === 'profile' ? (
              <g transform="translate(62 36)"><Profile /></g>
            ) : (
              <g fill="#5284c9">
                <path d="M56 27v-6h12v6" fill="none" />
                <rect x="45" y="27" width="34" height="22" rx="3" />
                <path d="M45 34q17 7 34 0M62 35v5" stroke="white" fill="none" />
              </g>
            )}
            <path d="M46 57h29m-29 9h19" stroke="#7095c5" strokeWidth="3" />
          </g>
          <g transform="rotate(36 89 48)">
            <g className="guide-pencil">
              <rect x="82" y="19" width="14" height="49" rx="3" fill="#ffb32f" />
              <path d="M82 29h14M86 35v26" stroke="#fff2bc" />
              <path d="M82 67h14l-7 14Z" fill="#ffe4ad" />
              <path d="m87 77 2 4 2-4" fill="currentColor" />
            </g>
          </g>
        </>
      );
    case 'search':
      return (
        <>
          <g transform="rotate(-8 55 54)">
            <path d="M42 38v-9a5 5 0 0 1 5-5h14a5 5 0 0 1 5 5v9" strokeWidth="5" />
            <rect x="20" y="35" width="70" height="47" rx="6" fill="#427bc2" />
            <path d="M20 41q0-6 6-6h58q6 0 6 6v12q-35 13-70 0Z" fill="#79abe7" />
            <rect x="50" y="54" width="10" height="12" rx="2" fill="#ffbf3f" />
          </g>
          <g className="guide-lens">
            <path d="m90 52 16 18" strokeWidth="12" />
            <path d="m90 52 16 18" stroke="#ffb32f" strokeWidth="7" />
            <circle cx="75" cy="36" r="23" fill="white" />
            <circle cx="75" cy="36" r="18" fill="#d7edff" stroke="#5b94d7" strokeWidth="1.5" />
            <path d="M65 35a10 10 0 0 1 9-9" stroke="white" strokeWidth="4" />
          </g>
        </>
      );
    case 'apply':
      return (
        <>
          <path d="m22 39 32-25q4-3 8 0l32 25v43H22Z" fill="#426eb5" />
          <g className="guide-letter">
            <rect x="32" y="14" width="52" height="49" rx="5" fill="white" />
            <path d="M44 27h19m-19 9h28m-28 9h20" stroke="#7095c5" strokeWidth="3" />
          </g>
          <path d="M22 39 58 62 94 39v38a5 5 0 0 1-5 5H27a5 5 0 0 1-5-5Z" fill="#ffbf3f" />
          <path d="M24 79 51 59q7-5 14 0l26 20" fill="#ffda88" />
          <Check />
        </>
      );
    case 'verify':
      return (
        <>
          <rect x="26" y="34" width="68" height="48" rx="3" fill="white" />
          <path d="M37 82V53h18v29" fill="#7eaee2" />
          <rect x="63" y="53" width="21" height="18" rx="2" fill="#d7edff" />
          <path d="M30 15h60l11 19H19Z" fill="#ffbf3f" />
          <path d="M42 16h12l-2 18H35Zm24 0h12l7 18H68Z" fill="white" stroke="none" />
          <path d="M19 34h82v3a8.2 8.2 0 0 1-16.4 0 8.2 8.2 0 0 1-16.4 0 8.2 8.2 0 0 1-16.4 0 8.2 8.2 0 0 1-16.4 0A8.2 8.2 0 0 1 19 37Z" fill="#ffb32f" />
          <Check />
        </>
      );
    case 'hire':
      return (
        <>
          <g transform="rotate(-13 46 45)">
            <rect x="19" y="26" width="41" height="50" rx="6" fill="#b9dcff" />
            <g transform="translate(39 52) scale(.8)"><Profile /></g>
          </g>
          <g transform="rotate(8 70 43)">
            <rect x="42" y="14" width="53" height="65" rx="6" fill="white" />
            <g transform="translate(68 40)"><Profile /></g>
            <path d="M55 61h24m-24 8h15" stroke="#7095c5" strokeWidth="3" />
          </g>
          <Check />
        </>
      );
  }
}

export function GuideIllustration({ art }: { art: Artwork }) {
  return (
    <svg viewBox="0 0 120 100" className="w-full text-[#193f70]" fill="none"
      stroke="currentColor" strokeWidth="2.5" strokeLinejoin="round" strokeLinecap="round">
      <ellipse cx="60" cy="50" rx="54" ry="46" fill="#edf4ff" stroke="none" />
      <Illustration art={art} />
    </svg>
  );
}
