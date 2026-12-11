import { keyOf } from './offer.js';
import { dieAt, drawSpots, pictureAt } from './pieces.js';
import { sound } from './sound.js';

// How long the first die of a roll takes to come to rest, how much longer each one after it, and how often it shows another face
const TUMBLE = 500;
const LATER = 100;
const FACE = 70;

const clatter = sound('dice', 6);
const patter = sound('pigs', 3);
const rattle = sound('tray', 1);

// The last two rows of a pig's pictures, with one that will touch another not there yet
const TUMBLING = Array.from({ length: 12 }, (_, step) => ({ backgroundPosition: pictureAt(12 + step, 6, 4), translate: '0', easing: 'step-end' }));

/** Where the dice lie that have been rolled since the host showed `before`, as the app's `rolled` has it. */
export function rolled(before, now) {
    if (!now || before?.match !== now.match) return [];

    const were = new Map(before.view.piles.map(({ id, rolls = [] }) => [keyOf(id), rolls]));
    const isRolled = ({ id, rolls }, position) => rolls[position] !== (were.get(keyOf(id))?.[position] ?? 0);

    return now.view.piles.flatMap((pile) => [...(pile.rolls ?? []).keys()].filter((position) => isRolled(pile, position)).map((position) => dieAt(pile, position)));
}

/** Lets dice at these `places` be heard, and those whose faces are seen tumble to rest. */
export function roll(page, places) {
    if (!places.length) return;

    const dice = [...page.querySelectorAll('[data-die]')].filter(({ dataset }) => places.includes(dataset.die));

    const tray = dice[0]?.closest('.shaker');
    (tray ? rattle : dice.some((die) => die.matches('.pig')) ? patter : clatter)();
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;

    tray?.animate(Array.from({ length: 11 }, (_, step) => ({ translate: `${(step % 2 ? 1 : -1) * (10 - step) * .4}%` })), { duration: 700 });
    dice.filter(({ dataset }) => dataset.face).forEach(tumble);
}

function tumble(die, position) {
    const duration = TUMBLE + LATER * position;
    const isPig = die.matches('.pig');
    // A pig turns in its pictures, and two do not tumble alike
    const way = isPig ? 0 : position % 2 ? -1 : 1;

    die.animate([
        { transform: `translateY(-60%) rotate(${540 * way}deg)`, easing: 'ease-in' },
        { transform: `rotate(${220 * way}deg)`, offset: .35, easing: 'ease-out' },
        { transform: `translateY(-20%) rotate(${90 * way}deg)`, offset: .6, easing: 'ease-in' },
        { transform: 'none' },
    ], { duration });
    if (isPig) die.firstChild.animate(TUMBLING, { duration: duration * .8, iterationStart: position % 2 / 2 });
    else if (die.matches('.odd')) die.querySelector('.face').animate([{ opacity: 0 }, { opacity: 0 }], { duration: duration * .8 });
    else turn(die, performance.now() + duration * .8);
}

/** Has a die show one face after another `until` then, and at last the one it has by now, if that is still seen. */
function turn(die, until, shown = Number(die.dataset.face)) {
    const face = Number(die.dataset.face);
    if (!face) return;

    const passing = performance.now() < until;
    const next = passing ? (shown + Math.floor(Math.random() * 5)) % 6 + 1 : face;

    die.replaceChildren(...drawSpots(next));
    if (passing) setTimeout(() => turn(die, until, next), FACE);
}
