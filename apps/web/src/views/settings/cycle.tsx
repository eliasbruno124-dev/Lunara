import { useEffect, useState } from 'preact/hooks';
import type { CycleProfile, SpecialMode } from '../../types';
import { useLunara } from '../../ui/context';
import { Button, SelectField, Switch, TextField } from '../../ui/controls';
import { NotLoaded } from './loading';

const MODES: readonly SpecialMode[] = [
  'NONE', 'HORMONAL_CONTRACEPTION', 'PREGNANCY', 'POSTPARTUM', 'MENOPAUSE_TRANSITION', 'PAUSED',
];

export function CycleProfileSettings() {
  const { lunara, state: { localMode, online, profile } } = useLunara();
  useEffect(() => void lunara.cycle.load(), [lunara, localMode, online]);
  if (!profile.value) return <NotLoaded failed={profile.status === 'failed'} onRetry={() => lunara.cycle.load()} />;
  return <ProfileForm profile={profile.value} saving={profile.status === 'saving'} />;
}

function ProfileForm({ profile, saving }: { profile: CycleProfile; saving: boolean }) {
  const { lunara, state: { localMode, online }, t } = useLunara();
  const locked = saving || (!localMode && !online);
  return (
    <div class="form">
      <p class="muted measure">{t('cycleSettingsHelp')}</p>
      <SelectField
        label={t('lifePhase')} help={t(profile.specialMode === 'NONE' ? 'lifePhaseHelp' : 'lifePhaseActive')} disabled={locked}
        options={MODES.map((mode) => ({ value: mode, label: t(`mode_${mode}`) }))} value={profile.specialMode}
        onValue={(specialMode) => lunara.cycle.save({ specialMode })}
      />
      <LengthSetting
        label={t('typicalCycle')} help={t('typicalCycleHelp')} min={15} max={90} locked={locked}
        stored={profile.typicalCycleLengthOptional} onSave={(days) => lunara.cycle.save({ typicalCycleLengthOptional: days })}
      />
      <LengthSetting
        label={t('typicalBleeding')} help={t('typicalBleedingHelp')} min={1} max={14} locked={locked}
        stored={profile.typicalPeriodLengthOptional} onSave={(days) => lunara.cycle.save({ typicalPeriodLengthOptional: days })}
      />
      <div class="switches">
        <Switch
          label={t('showForecast')} help={t('showForecastHelp')} checked={!profile.predictionPaused} disabled={locked}
          onChange={(shown) => lunara.cycle.save({ predictionPaused: !shown })}
        />
        <Switch
          label={t('showFertility')} help={t('showFertilityHelp')} checked={profile.fertilityPredictionEnabled} disabled={locked}
          onChange={(shown) => lunara.cycle.save({ fertilityPredictionEnabled: shown })}
        />
      </div>
      {localMode || online ? null : <p class="muted">{t('settingsNeedConnection')}</p>}
    </div>
  );
}

/** A number of days that may stay empty. Saved on its own, so a slip never affects other settings. */
function LengthSetting({ label, help, min, max, stored, locked, onSave }: {
  label: string;
  help: string;
  min: number;
  max: number;
  stored: number | null;
  locked: boolean;
  onSave: (days: number | null) => unknown;
}) {
  const { t } = useLunara();
  const known = stored === null ? '' : String(stored);
  const [value, setValue] = useState(known);
  useEffect(() => setValue(known), [known]);
  const days = value === '' ? null : Number(value);
  const valid = days === null || (Number.isInteger(days) && days >= min && days <= max);
  return (
    <form
      class="length-setting" onSubmit={(event) => {
        event.preventDefault();
        if (valid) void onSave(days);
      }}
    >
      <TextField
        label={label} help={help} class="short" type="number" inputMode="numeric" min={min} max={max} disabled={locked}
        value={value} error={valid ? null : t('daysBetween', { min, max })} onValue={setValue}
      />
      {value !== known ? <Button type="submit" disabled={locked || !valid}>{t('save')}</Button> : null}
    </form>
  );
}
