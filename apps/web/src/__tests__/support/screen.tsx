import { render } from 'preact';
import { act } from 'preact/test-utils';
import type { Lunara } from '../../app/lunara';
import { LunaraProvider } from '../../ui/context';
import { App } from '../../views/app';

const INLINE = new Set(['SPAN', 'A', 'STRONG', 'CODE']);

const normalized = (text: string | null | undefined) => (text ?? '').replaceAll(/\s+/gu, ' ').trim();

/** Like textContent, but paragraphs and rows do not run into each other. */
function textOf(node: Node): string {
  if (node.nodeType === Node.TEXT_NODE) return node.textContent ?? '';
  const text = [...node.childNodes].map(textOf).join('');
  return node instanceof HTMLElement && !INLINE.has(node.tagName) ? ` ${text} ` : text;
}

/** What a screen reader would call the element. */
export function nameOf(element: Element): string {
  const label = element.getAttribute('aria-label');
  if (label) return label;
  const labelledBy = element.getAttribute('aria-labelledby');
  if (labelledBy) return normalized(document.getElementById(labelledBy)?.textContent);
  return normalized(element.id ? document.querySelector(`label[for="${element.id}"]`)?.firstChild?.textContent : '')
    || normalized(element.textContent);
}

/** The whole app in a document, read and used the way a person does: by names and texts, not by classes. */
export class Screen {
  private readonly root = document.createElement('div');

  constructor(private readonly lunara: Lunara) {}

  async open(): Promise<this> {
    document.body.replaceChildren(this.root);
    await act(() => render(<LunaraProvider lunara={this.lunara}><App /></LunaraProvider>, this.root));
    await this.settled();
    return this;
  }

  close(): void {
    render(null, this.root);
    this.root.remove();
  }

  /** Everything that is on the screen, as one line. */
  get text(): string {
    return normalized(textOf(this.root));
  }

  get heading(): string {
    return normalized(this.root.querySelector('h1')?.textContent);
  }

  all<Kind extends Element = HTMLElement>(selector: string): Kind[] {
    return [...this.root.querySelectorAll<Kind>(selector)];
  }

  names(selector: string): string[] {
    return this.all(selector).map(nameOf);
  }

  find<Kind extends HTMLElement = HTMLElement>(selector: string, name: string): Kind {
    const found = this.all<Kind>(selector).filter((element) => nameOf(element) === name);
    if (found.length !== 1) {
      throw new Error(`${found.length} elements for ${selector} named "${name}", on the screen: ${this.names(selector).join(' | ')}`);
    }
    return found[0]!;
  }

  button(name: string): HTMLButtonElement {
    return this.find('button', name);
  }

  field(name: string): HTMLInputElement {
    return this.find('input, textarea, select', name);
  }

  async press(name: string): Promise<void> {
    await this.click(this.button(name));
  }

  async click(element: HTMLElement): Promise<void> {
    await act(() => {
      element.focus();
      element.click();
    });
    await this.settled();
  }

  /** Presses in one place and lets go in another, as when somebody selects text. */
  async drag(from: Element, to: Element): Promise<void> {
    await act(() => {
      from.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true }));
      to.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    });
    await this.settled();
  }

  /** What the system's file picker does with the file somebody has chosen. */
  async choose(button: string, file: File): Promise<void> {
    const input = this.button(button).previousElementSibling as HTMLInputElement;
    Object.defineProperty(input, 'files', { configurable: true, value: [file] });
    await this.press(button);
    await act(() => {
      input.dispatchEvent(new Event('change', { bubbles: true }));
    });
    await this.settled();
  }

  async type(name: string, value: string): Promise<void> {
    const field = this.field(name);
    await act(() => {
      field.value = value;
      field.dispatchEvent(new Event('input', { bubbles: true }));
    });
  }

  async key(element: Element, key: string): Promise<void> {
    await act(() => {
      element.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
    });
    await this.settled();
  }

  /** Lets requests, storage and rendering finish that the last action has started. */
  async settled(): Promise<void> {
    // One quiet round is not enough: one "Loading…" may be followed by the next.
    for (let quiet = 0, before = ''; quiet < 3; quiet += 1) {
      await act(async () => {
        await new Promise((resolve) => setTimeout(resolve, 8));
      });
      if (this.root.innerHTML !== before) quiet = 0;
      before = this.root.innerHTML;
    }
  }
}
