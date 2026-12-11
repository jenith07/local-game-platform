import { h } from './dom.js';

const ROWS = ['QWERTYUIOP', 'ASDFGHJKL', 'ZXCVBNM'];

/** How what is typed reads so far, as the app's Move.Write has it. */
const line = ({ text, most, blanks }) => (blanks ? [...text].reduce((filled, letter) => filled.replace('_', letter), blanks) : `${text}_`.slice(0, most));

/** What is typed so far, in room that is kept for it. */
export function typedLine(typed) {
    const shown = typed ? line(typed) : '';

    return h('output', { class: 'typed', 'aria-live': 'polite', style: `--letters: ${shown.length || 1}` }, shown);
}

/** Keys to call a letter or to type with, as the app's Keyboard.kt. */
export function keyboard({ typed, keys }, act) {
    const button = (name, looks, isLive, label = name) => h('button', { class: looks, disabled: !isLive, 'aria-label': label, onclick: () => act.key(name) }, { Backspace: '⌫', ' ': '␣' }[name] ?? name);
    const letter = (name) => button(name, '', typed || keys.has(name));

    return h('div', { class: 'keyboard' },
        typedLine(typed),
        ROWS.map((row, at) => h('div', {},
            at === 2 && button(' ', 'wide', typed?.spaced, 'Space'),
            [...row].map(letter),
            at === 2 && button('Backspace', 'wide', typed))),
    );
}
