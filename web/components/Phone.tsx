// A phone frame showing one of the app's screen designs (sample data).
export function Phone({ screen, label, large }: { screen: string; label: string; large?: boolean }) {
  return (
    <div className={large ? 'mk-phone lg' : 'mk-phone'}>
      <iframe src={`/screens/${screen}.html`} title={`${label} (sample screen)`} loading="lazy" tabIndex={-1} scrolling="no" />
    </div>
  );
}
