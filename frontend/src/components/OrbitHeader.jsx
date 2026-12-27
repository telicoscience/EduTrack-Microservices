export default function OrbitHeader({ role, title, subtitle, heading: Heading = "h1" }) {
  return (
    <div className="orbit-hero">
      <div>
        <strong>{role}</strong>
        <Heading>{title}</Heading>
        <p>{subtitle}</p>
      </div>
      <svg aria-hidden="true" viewBox="0 0 500 194" width="500" height="194">
        {[0, 28, 56, 84, 112, 140].map(x => (
          <ellipse key={x} cx="190" cy="90" rx="181" ry="72" fill="none"
            stroke="#7A99FE" transform={`translate(${x} 0) rotate(-19 190 90)`} />
        ))}
        <circle cx="198" cy="53" r="29" fill="#FFBE50" />
        <path fill="#65E4BF" d="M280 189L307 117A76 76 0 1 1 351 216Z" />
        <path d="M255 123h60m-30-30v60" fill="none" stroke="white" strokeWidth="18" strokeLinecap="round" />
      </svg>
    </div>
  );
}
