import { Icon } from './Icon';

export function EmptyState({ title, description, action, icon = 'inbox', compact = false }) {
  return (
    <div className={`empty-state ${compact ? 'empty-state--compact' : ''}`}>
      <span className="empty-state__icon"><Icon name={icon} size={22} /></span>
      <div>
        <h3>{title}</h3>
        {description && <p>{description}</p>}
      </div>
      {action}
    </div>
  );
}
