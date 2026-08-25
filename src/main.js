import * as THREE from 'three';

const host = document.querySelector('#scene-host');
const modeTitle = document.querySelector('#mode-title');
const status = document.querySelector('#status');
const themeReadout = document.querySelector('#theme-readout');
const positionReadout = document.querySelector('#position-readout');
const hint = document.querySelector('#hint');
const controls = [...document.querySelectorAll('.control')];

const themes = [
  { name: 'EMERALD', color: 0x83ffd0 },
  { name: 'CYAN', color: 0x88efff },
  { name: 'AMBER', color: 0xffc668 },
  { name: 'VIOLET', color: 0xf1a6ff },
];

let themeIndex = 0;
let focusedIndex = 0;
let moveMode = false;
let spinning = false;
let position = { x: 0, y: 0 };

const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(32, 1, 0.01, 20);
camera.position.set(0, 0, 2.2);

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'low-power' });
renderer.setClearColor(0x000000, 0);
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.outputColorSpace = THREE.SRGBColorSpace;
host.append(renderer.domElement);

const glyph = new THREE.Group();
const coreMaterial = new THREE.MeshBasicMaterial({ color: themes[0].color });
const lineMaterial = new THREE.MeshBasicMaterial({ color: themes[0].color, wireframe: true, transparent: true, opacity: 0.88 });
glyph.add(new THREE.Mesh(new THREE.OctahedronGeometry(0.19, 0), coreMaterial));

const ringA = new THREE.Mesh(new THREE.TorusGeometry(0.29, 0.009, 8, 48), new THREE.MeshBasicMaterial({ color: themes[0].color }));
const ringB = new THREE.Mesh(new THREE.TorusGeometry(0.34, 0.007, 8, 48), new THREE.MeshBasicMaterial({ color: themes[0].color }));
ringA.rotation.x = Math.PI / 2.35;
ringB.rotation.y = Math.PI / 2.5;
glyph.add(ringA, ringB, new THREE.Mesh(new THREE.IcosahedronGeometry(0.39, 1), lineMaterial));
scene.add(glyph);

function beep(frequency = 640) {
  const Context = window.AudioContext || window.webkitAudioContext;
  if (!Context) return;
  const context = beep.context || (beep.context = new Context());
  if (context.state === 'suspended') context.resume().catch(() => {});
  const oscillator = context.createOscillator();
  const gain = context.createGain();
  oscillator.frequency.value = frequency;
  gain.gain.setValueAtTime(0.05, context.currentTime);
  gain.gain.exponentialRampToValueAtTime(0.001, context.currentTime + 0.06);
  oscillator.connect(gain).connect(context.destination);
  oscillator.start();
  oscillator.stop(context.currentTime + 0.06);
}

function updateReadout(message = 'DISPLAY READY') {
  const x = position.x >= 0 ? `+${position.x}` : position.x;
  const y = position.y >= 0 ? `+${position.y}` : position.y;
  themeReadout.textContent = themes[themeIndex].name;
  positionReadout.textContent = `X ${x} · Y ${y}`;
  status.textContent = message;
}

function setFocusedControl(index, shouldFocus = true) {
  focusedIndex = (index + controls.length) % controls.length;
  controls.forEach((control, currentIndex) => control.classList.toggle('is-focused', currentIndex === focusedIndex));
  if (shouldFocus) controls[focusedIndex].focus({ preventScroll: true });
}

function applyTheme() {
  const theme = themes[themeIndex];
  coreMaterial.color.setHex(theme.color);
  lineMaterial.color.setHex(theme.color);
  ringA.material.color.setHex(theme.color);
  ringB.material.color.setHex(theme.color);
  updateReadout(`THEME: ${theme.name}`);
}

function setMoveMode(next) {
  moveMode = next;
  controls[0].setAttribute('aria-pressed', String(next));
  modeTitle.textContent = next ? 'Move glyph' : 'Ready';
  hint.textContent = next ? 'D-pad moves glyph · Select exits' : 'D-pad to choose · Select to activate';
  updateReadout(next ? 'MOVE MODE' : 'DISPLAY READY');
}

function resetGlyph() {
  position = { x: 0, y: 0 };
  glyph.position.set(0, 0, 0);
  glyph.rotation.set(0, 0, 0);
  spinning = false;
  controls[2].setAttribute('aria-pressed', 'false');
  setMoveMode(false);
  updateReadout('RESET COMPLETE');
}

function moveGlyph(key) {
  const amount = 0.12;
  if (key === 'ArrowLeft') position.x = Math.max(-3, position.x - 1);
  if (key === 'ArrowRight') position.x = Math.min(3, position.x + 1);
  if (key === 'ArrowUp') position.y = Math.min(3, position.y + 1);
  if (key === 'ArrowDown') position.y = Math.max(-3, position.y - 1);
  glyph.position.set(position.x * amount, position.y * amount, 0);
  updateReadout('POSITION UPDATED');
  beep(520);
}

function activate(control) {
  switch (control.dataset.action) {
    case 'move':
      setMoveMode(!moveMode);
      break;
    case 'theme':
      themeIndex = (themeIndex + 1) % themes.length;
      applyTheme();
      break;
    case 'spin':
      spinning = !spinning;
      control.setAttribute('aria-pressed', String(spinning));
      updateReadout(spinning ? 'SPIN ENABLED' : 'SPIN PAUSED');
      break;
    case 'reset':
      resetGlyph();
      break;
  }
  beep(spinning ? 900 : 700);
}

function nextControl(key) {
  const row = Math.floor(focusedIndex / 2);
  const column = focusedIndex % 2;
  if (key === 'ArrowLeft' || key === 'ArrowRight') setFocusedControl(row * 2 + ((column + 1) % 2));
  if (key === 'ArrowUp' || key === 'ArrowDown') setFocusedControl(((row + 1) % 2) * 2 + column);
}

controls.forEach((control, index) => {
  control.addEventListener('focus', () => setFocusedControl(index, false));
  control.addEventListener('click', () => activate(control));
});

window.addEventListener('keydown', (event) => {
  const isArrow = ['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key);
  const isSelect = event.key === 'Enter' || event.key === ' ';
  const isBack = event.key === 'Escape' || event.key === 'Backspace';
  if (!isArrow && !isSelect && !isBack) return;
  event.preventDefault();
  if (moveMode && isArrow) return moveGlyph(event.key);
  if (moveMode && (isSelect || isBack)) return setMoveMode(false);
  if (isArrow) return nextControl(event.key);
  if (isSelect) activate(controls[focusedIndex]);
});

function resize() {
  const { width, height } = host.getBoundingClientRect();
  camera.aspect = width / height;
  camera.updateProjectionMatrix();
  renderer.setSize(width, height, false);
}

new ResizeObserver(resize).observe(host);
resize();
setFocusedControl(0, false);
updateReadout();

renderer.setAnimationLoop(() => {
  ringA.rotation.z += 0.012;
  ringB.rotation.x -= 0.009;
  if (spinning) glyph.rotation.y += 0.035;
  renderer.render(scene, camera);
});
