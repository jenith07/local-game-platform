// As the app's LetterGrid, which says why

export const SIDE = 4;

const lettersOn = (die) => die?.letters ?? '';

const isNear = (one, other) => Math.abs(one - other) <= 1;

export const touch = (one, other) => isNear(one % SIDE, other % SIDE) && isNear(Math.floor(one / SIDE), Math.floor(other / SIDE));

export const spelled = (dice, path) => path.map((at) => lettersOn(dice[at])).join('');

/** A way to spell `word`, if there is any, that goes on from the dice `so` far. */
export function pathOf(dice, word, so = []) {
    if (!word) return so;

    for (const [at, die] of dice.entries()) {
        const letters = lettersOn(die);
        const isNext = letters && word.startsWith(letters) && !so.includes(at) && (!so.length || touch(so.at(-1), at));
        const path = isNext && pathOf(dice, word.slice(letters.length), [...so, at]);
        if (path) return path;
    }

    return null;
}

/** Where `path` goes once a die is touched: on to it, back to it, back from it if it was the last, or all anew. */
export function touched(path, die) {
    if (path.at(-1) === die) return path.slice(0, -1);
    if (path.includes(die)) return path.slice(0, path.indexOf(die) + 1);

    return path.length && touch(path.at(-1), die) ? [...path, die] : [die];
}
