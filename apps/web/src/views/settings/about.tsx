import { useLunara } from '../../ui/context';
import { Button, LinkButton } from '../../ui/controls';

const SOURCE_URL = 'https://github.com/eliasbruno124-dev/Lunara';

export function AboutSettings() {
  const { lunara, state: { installPrompt, localMode, meta }, t } = useLunara();
  const installed = window.matchMedia('(display-mode: standalone)').matches;
  return (
    <div class="form">
      <p class="measure">{t('aboutLunara')}</p>
      <p class="muted measure">{t('medicalLimits')}</p>
      <dl class="log">
        <div><dt class="muted">{t('versionApp')}</dt><dd>{__APP_VERSION__}</dd></div>
        {meta && !localMode ? <div><dt class="muted">{t('versionServer')}</dt><dd>{meta.version}</dd></div> : null}
      </dl>
      {installed ? null : (
        <section class="form block">
          <h3 class="value-small">{t('installTitle')}</h3>
          <p class="muted measure">{t(installPrompt ? 'installHelp' : 'installByHand')}</p>
          {installPrompt ? <Button class="fit" onClick={() => lunara.install()}>{t('install')}</Button> : null}
        </section>
      )}
      <section class="form block">
        <h3 class="value-small">{t('androidTitle')}</h3>
        <p class="muted measure">{t('androidHelp')}</p>
        {/* A plain download keeps the sign-in of a gateway in front of Lunara. */}
        <a class="button secondary fit" href="/api/v1/downloads/lunara.apk" download="lunara.apk">{t('androidDownload')}</a>
      </section>
      <section class="block">
        <ul class="links">
          <li><a href={SOURCE_URL} target="_blank" rel="noopener noreferrer">{t('sourceCode')}</a></li>
          <li><a href="/licenses.txt" target="_blank" rel="noopener">{t('licenses')}</a></li>
          <li><LinkButton onClick={() => lunara.open({ kind: 'support' })}>{t('supportLink')}</LinkButton></li>
        </ul>
      </section>
    </div>
  );
}
