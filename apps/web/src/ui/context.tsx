import { createContext, type ComponentChildren } from 'preact';
import { useContext, useEffect, useMemo, useState } from 'preact/hooks';
import type { Lunara } from '../app/lunara';
import type { AppState } from '../app/state';
import { translate, type MessageKey, type MessageValues } from '../i18n';
import type { Language } from '../types';

export type Translate = (key: MessageKey, values?: MessageValues) => string;

export interface Surface {
  lunara: Lunara;
  state: Readonly<AppState>;
  language: Language;
  t: Translate;
}

const SurfaceContext = createContext<Surface | null>(null);

/** Everything a view needs: the current state, the actions and the texts. */
export function useLunara(): Surface {
  const surface = useContext(SurfaceContext);
  if (!surface) throw new Error('This component is only available inside LunaraProvider');
  return surface;
}

export function LunaraProvider({ lunara, children }: { lunara: Lunara; children: ComponentChildren }) {
  const [state, setState] = useState(lunara.store.state);
  useEffect(() => {
    const update = () => setState(lunara.store.state);
    // Something may have changed between the first render and this effect.
    update();
    return lunara.store.subscribe(update);
  }, [lunara]);
  const surface = useMemo<Surface>(() => ({
    lunara,
    state,
    language: state.language,
    t: (key, values) => translate(state.language, key, values),
  }), [lunara, state]);
  return <SurfaceContext.Provider value={surface}>{children}</SurfaceContext.Provider>;
}
