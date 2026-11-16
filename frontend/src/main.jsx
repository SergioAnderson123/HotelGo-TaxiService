import { createRoot } from 'react-dom/client';
import LightRays from './rb/LightRays';
import Aurora from './rb/Aurora';
import BlurText from './rb/BlurText';
import ShinyText from './rb/ShinyText';
import GradientText from './rb/GradientText';
import CountUp from './rb/CountUp';
import BounceCards from './rb/BounceCards';

/**
 * Registro de componentes de React Bits disponibles para las plantillas.
 * Uso en HTML:  <div data-rb="BlurText" data-props='{"text":"Hola"}'></div>
 */
const REGISTRY = { LightRays, Aurora, BlurText, ShinyText, GradientText, CountUp, BounceCards };
const roots = new WeakMap();

function mount(el) {
  if (roots.has(el)) return;
  const Component = REGISTRY[el.dataset.rb];
  if (!Component) {
    console.warn('[HotelGoRB] componente desconocido:', el.dataset.rb);
    return;
  }
  let props = {};
  try {
    props = el.dataset.props ? JSON.parse(el.dataset.props) : {};
  } catch (e) {
    console.warn('[HotelGoRB] data-props invalido en', el, e);
  }
  const root = createRoot(el);
  roots.set(el, root);
  root.render(<Component {...props} />);
}

export function mountAll(scope = document) {
  scope.querySelectorAll('[data-rb]').forEach(mount);
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', () => mountAll());
} else {
  mountAll();
}

export { mount, REGISTRY };
