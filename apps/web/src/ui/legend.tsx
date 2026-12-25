import { useLunara } from './context';

/** Names the marks. Only what can appear is listed. */
export function Legend({ recorded, assumed, expected, fertile }: Record<'recorded' | 'assumed' | 'expected' | 'fertile', boolean>) {
  const { t } = useLunara();
  if (!recorded && !assumed && !expected && !fertile) return null;
  return (
    <ul class="legend small">
      {recorded ? <li><span class="swatch recorded" aria-hidden="true" />{t('legendRecorded')}</li> : null}
      {assumed ? <li><span class="swatch assumed" aria-hidden="true" />{t('legendAssumed')}</li> : null}
      {expected ? <li><span class="swatch expected" aria-hidden="true" />{t('legendExpected')}</li> : null}
      {fertile ? <li><span class="swatch fertile" aria-hidden="true" />{t('legendFertile')}</li> : null}
    </ul>
  );
}
