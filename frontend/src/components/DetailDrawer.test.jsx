import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { DetailDrawer } from './DetailDrawer';

describe('DetailDrawer', () => {
  it('traps focus, closes with Escape, and restores focus', async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    function Harness() {
      const [open, setOpen] = useState(false);
      const close = () => { onClose(); setOpen(false); };
      return <><button type="button" onClick={() => setOpen(true)}>Open details</button><DetailDrawer open={open} title="Synthetic transfer" onClose={close} footer={<button type="button">Footer action</button>}><button type="button">First action</button><button type="button">Last body action</button></DetailDrawer></>;
    }
    render(<Harness />);
    const trigger = screen.getByRole('button', { name: 'Open details' });
    await user.click(trigger);
    expect(screen.getByRole('dialog', { name: 'Synthetic transfer' })).toBeInTheDocument();
    expect(screen.getByRole('group', { name: 'Available actions' })).toContainElement(screen.getByRole('button', { name: 'Footer action' }));
    expect(screen.getByRole('button', { name: 'Close details' })).toHaveFocus();
    await user.tab({ shift: true });
    expect(screen.getByRole('button', { name: 'Footer action' })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole('button', { name: 'Close details' })).toHaveFocus();
    await user.keyboard('{Escape}');
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(trigger).toHaveFocus();
  });
});
