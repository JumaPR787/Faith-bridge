/** Nieve decorativa en CSS (determinista para no romper la hidratación). */
export function Snow({ count = 36 }: { count?: number }) {
  return (
    <div aria-hidden className="pointer-events-none fixed inset-0 overflow-hidden">
      {Array.from({ length: count }, (_, i) => {
        const size = 2 + ((i * 7) % 5);
        return (
          <span
            key={i}
            className="snowflake"
            style={{
              left: `${(i * 37) % 100}%`,
              width: size,
              height: size,
              opacity: 0.25 + ((i * 13) % 6) / 10,
              animationDuration: `${9 + ((i * 5) % 11)}s`,
              animationDelay: `-${(i * 3) % 14}s`,
              ["--drift" as string]: `${((i % 2 ? 1 : -1) * (10 + ((i * 11) % 40)))}px`,
            }}
          />
        );
      })}
    </div>
  );
}
