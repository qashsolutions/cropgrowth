import { Icon } from './Icon';

export function Soon({ title }: { title: string }) {
  return (
    <>
      <h1>{title}</h1>
      <div className="card"><span className="tag"><Icon name="clock" />Coming next.</span></div>
    </>
  );
}
