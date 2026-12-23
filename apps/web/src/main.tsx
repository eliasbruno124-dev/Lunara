import { render } from 'preact';
import { registerSW } from 'virtual:pwa-register';
import { Lunara } from './app/lunara';
import './styles/index.css';
import { LunaraProvider } from './ui/context';
import { App } from './views/app';

const lunara = new Lunara();

render(<LunaraProvider lunara={lunara}><App /></LunaraProvider>, document.getElementById('app')!);
registerSW({ onNeedReload: () => lunara.updateReady() });
void lunara.start();
