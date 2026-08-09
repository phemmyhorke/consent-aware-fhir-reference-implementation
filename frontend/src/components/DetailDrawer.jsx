import { useEffect, useRef } from 'react';
import { Icon } from './Icon';

export function DetailDrawer({ open, title, eyebrow, children, footer, onClose, labelledBy = 'detail-drawer-title' }) {
  const closeRef = useRef(null);
  const drawerRef = useRef(null);
  const priorFocus = useRef(null);
  const closeHandlerRef = useRef(onClose);

  useEffect(() => {
    closeHandlerRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!open) return undefined;
    priorFocus.current = document.activeElement;
    const priorOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    closeRef.current?.focus();
    const onKeyDown = (event) => {
      if (event.key === 'Escape') closeHandlerRef.current();
      if (event.key === 'Tab') {
        const focusable = [...drawerRef.current.querySelectorAll('button:not(:disabled), [href], input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])')];
        if (focusable.length === 0) return;
        const first = focusable[0];
        const last = focusable.at(-1);
        if (event.shiftKey && document.activeElement === first) {
          event.preventDefault();
          last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          first.focus();
        }
      }
    };
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.body.style.overflow = priorOverflow;
      priorFocus.current?.focus?.();
    };
  }, [open]);

  if (!open) return null;

  return (
    <div className="drawer-layer">
      <div className="drawer-backdrop" aria-hidden="true" onClick={onClose} />
      <aside ref={drawerRef} className="detail-drawer" role="dialog" aria-modal="true" aria-labelledby={labelledBy}>
        <header className="detail-drawer__header">
          <div>
            {eyebrow && <p className="eyebrow">{eyebrow}</p>}
            <h2 id={labelledBy}>{title}</h2>
          </div>
          <button ref={closeRef} className="icon-button" type="button" onClick={onClose} aria-label="Close details">
            <Icon name="x" />
          </button>
        </header>
        <div className="detail-drawer__body">{children}</div>
        {footer && <footer className="detail-drawer__footer" role="group" aria-label="Available actions">{footer}</footer>}
      </aside>
    </div>
  );
}
