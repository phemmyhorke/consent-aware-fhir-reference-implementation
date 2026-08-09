import { Icon } from './Icon';

export function InlineNotice({ tone = 'info', children }) {
  if (!children) return null;
  return (
    <div className={`inline-notice inline-notice--${tone}`} role={tone === 'danger' ? 'alert' : 'status'}>
      <Icon name={tone === 'danger' ? 'alert-circle' : tone === 'success' ? 'check-circle-2' : 'info'} />
      <span>{children}</span>
    </div>
  );
}
