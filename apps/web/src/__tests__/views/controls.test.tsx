// @vitest-environment happy-dom
import { render } from 'preact';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Button, useBusy } from '../../ui/controls';

const rendered = () => new Promise((resolve) => setTimeout(resolve, 20));

afterEach(() => render(null, document.body));

describe('a button that starts something slow', () => {
  it('starts it once and keeps the keyboard focus', async () => {
    let finish = () => {};
    const action = vi.fn(() => new Promise<void>((resolve) => {
      finish = resolve;
    }));
    function Probe() {
      const [busy, run] = useBusy();
      return <Button busy={busy} onClick={() => run(action)}>Save</Button>;
    }
    render(<Probe />, document.body);
    const button = document.querySelector('button')!;
    button.focus();
    button.click();
    button.click();
    await rendered();
    button.click();
    expect(action).toHaveBeenCalledTimes(1);
    expect([button.disabled, button.getAttribute('aria-disabled')]).toEqual([false, 'true']);
    expect(document.activeElement).toBe(button);

    finish();
    await rendered();
    expect(button.hasAttribute('aria-disabled')).toBe(false);
    button.click();
    expect(action).toHaveBeenCalledTimes(2);
  });
});
