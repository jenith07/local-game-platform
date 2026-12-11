import { h } from './dom.js';
import { follow } from './drag.js';
import { SIDE, pathOf, spelled, touch, touched } from './letters.js';
import { dieAt } from './pieces.js';

// As the app's LetterTray.kt: how wide the rim is, for how far apart the dice are, and how near the middle of one a drag takes it in
const RIM = .3;
const NEAR = .4;
const TRAY = SIDE + RIM * 2;

// Those that could be taken for another if they lay the other way around
const BARRED = ['M', 'W', 'Z'];

const TICK = 250;

// The dice that what is typed is spelled with
let path = [];
let spell;
let write;

const trail = () => path.map((die, at) => `${at ? 'L' : 'M'}${RIM + die % SIDE + .5} ${RIM + Math.floor(die / SIDE) + .5}`).join('');

/** A tray of letter dice, which has a lid on until they are seen, with a sand timer beside it. Words are spelled by dragging across the dice or clicking them one by one. */
export function letterTray(pile, typed, timer, act) {
    const { pieces, rolls } = pile;
    const text = typed?.text ?? '';
    if (spelled(pieces, path) !== text) path = pathOf(pieces, text) ?? [];

    spell = (die, from) => {
        path = from === undefined ? touched(path, die) : [from, die];
        act.choose({ ...typed, text: spelled(pieces, path) });
    };
    write = act.write;

    function die(piece, position) {
        const letters = piece?.letters ?? '';
        const askew = piece ? piece.turns * 90 : (position * 47 + rolls[0] * 31 + position * rolls[0] * 13) % 90;
        const looks = `letter-die ${BARRED.includes(letters) ? 'barred' : ''} ${path.includes(position) ? 'spelled' : ''}`;
        // The browser's own click comes after the die has been taken in, unless it was made with a key
        const onclick = ({ detail }) => detail || spell(position);

        return h('button', { class: looks, disabled: !typed, style: `--askew: ${askew}deg`, 'data-die': dieAt(pile, position), 'aria-label': letters, onclick }, h('b', {}, letters.slice(0, 1) + letters.slice(1).toLowerCase()));
    }

    return h('div', { class: 'letters' },
        h('div', { class: `shaker ${pieces.includes(null) ? 'lidded' : ''}` },
            pieces.map(die),
            h('svg', { class: 'trail', viewBox: `0 0 ${TRAY} ${TRAY}` }, h('path', { d: trail() }))),
        sandTimer(timer),
    );
}

const leftOf = ({ lasts, end }) => Math.min(Math.max((end - performance.now()) / lasts, 0), 1);

/** All of it has run through one that has not been turned over. */
function sandTimer({ lasts = 1, end = 0 } = {}) {
    const left = leftOf({ lasts, end });

    return h('svg', { class: 'sand', viewBox: '0 0 14 61', role: 'img', 'aria-label': `${Math.ceil(left * lasts / 1000)} seconds left`, 'data-lasts': lasts, 'data-end': end, style: `--left: ${left}` },
        h('path', { class: 'glass', d: 'M3 5H11C11 22 10 26 7.4 30.5C10 35 11 39 11 56H3C3 39 4 35 6.6 30.5C4 26 3 22 3 5Z' }),
        h('path', { class: 'above', d: 'M3.4 12H10.6C10.3 23 9.6 26.6 7 30.5C4.4 26.6 3.7 23 3.4 12Z' }),
        h('path', { class: 'below', d: 'M3 56C3 46 3.2 40 3.6 37Q7 33 10.4 37C10.8 40 11 46 11 56Z' }),
        left > 0 && h('path', { class: 'thread', d: 'M7 30V56' }),
        h('path', { class: 'caps', d: 'M0 0H14V4H0ZM0 57H14V61H0Z' }),
    );
}

setInterval(() => {
    for (const sand of document.querySelectorAll('.sand')) sand.style.setProperty('--left', leftOf(sand.dataset));
}, TICK);

/** A die is taken in as soon as it is touched, and then each that a drag goes on to, whose end writes the word down. */
addEventListener('pointerdown', (down) => {
    const first = down.target.closest?.('.letter-die:enabled');
    if (!first || down.button) return;

    const dice = [...first.parentNode.querySelectorAll('.letter-die')];
    let last = dice.indexOf(first);
    let isDragged = false;
    spell(last);

    function drag({ clientX, clientY }) {
        const at = dice.findIndex((die) => {
            const { left, top, width, height } = die.getBoundingClientRect();

            return Math.hypot(clientX - left - width / 2, clientY - top - height / 2) < width * NEAR;
        });
        // Dragged too fast, it may not have been over the one between
        if (at < 0 || at === last || !touch(at, last)) return;

        // Whatever was clicked before it is no part of its word
        spell(at, isDragged ? undefined : last);
        isDragged = true;
        last = at;
    }

    follow(down, drag, () => isDragged && write());
});
