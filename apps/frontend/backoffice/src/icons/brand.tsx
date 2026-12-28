// WHY: marca neutra até a identidade visual ser definida; troque o desenho e o texto mantendo as duas alturas e as
// classes do CoreUI, que escolhem qual das duas aparece com o menu aberto ou recolhido.
function Mark() {
  return (
    <>
      <rect height="26" rx="7" width="26" x="3" y="3" />
      <path
        d="M10 10h5v5h-5zm7 0h5v5h-5zm-7 7h5v5h-5zm7 0h5v5h-5z"
        style={{ fill: 'var(--cui-sidebar-bg, #212631)' }}
      />
    </>
  );
}

/** O símbolo sozinho, que aparece com o menu recolhido. */
export function BrandSignet() {
  return (
    <svg
      aria-hidden="true"
      className="sidebar-brand-narrow"
      height={32}
      viewBox="0 0 32 32"
    >
      <g fill="currentColor">
        <Mark />
      </g>
    </svg>
  );
}

interface BrandLogoProps {
  /** O nome do painel; vazio enquanto a configuração não chega. */
  readonly name: string;
}

/**
 * O símbolo com o nome do painel, que aparece com o menu aberto.
 *
 * WHY: o nome vem do ambiente e entra como texto do React, que o escapa; dentro de um SVG em string, um `<` ou `&` no
 * nome viraria marcação.
 */
export function BrandLogo({ name }: Readonly<BrandLogoProps>) {
  return (
    <svg
      aria-hidden="true"
      className="sidebar-brand-full"
      height={32}
      viewBox="0 0 200 32"
    >
      <g fill="currentColor">
        <Mark />
        <text
          fontFamily="system-ui, -apple-system, 'Segoe UI', sans-serif"
          fontSize="15"
          fontWeight="600"
          x="38"
          y="21.5"
        >
          {name}
        </text>
      </g>
    </svg>
  );
}
