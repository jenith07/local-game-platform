import './drag.js';
import { draw } from './draw.js';
import { launch } from './launch.js';
import { Line } from './line.js';
import { Offer, covers, keyOf } from './offer.js';
import { deckOf, lookOf } from './pieces.js';
import { ALL_FACE, PRINTS } from './prints.js';
import { roll, rolled } from './roll.js';
import { sound } from './sound.js';

// A move newly offered, or made again, can be clicked once it has been on screen a moment, so that a click already on its
// way lands on nothing, or at once in a game with no choices
const SETTLE = 400;

// For a move that seats race to make: less than anyone takes to see it and click
const GLIMPSE = 150;

// What is heard as a piece of each kind comes to another pile
const CHECKER = sound('checker', 3);
const FLAP = sound('flap', 3);
const MOVED = { DOMINO: sound('tile', 4), CHECKER, MARK: CHECKER, CHESSMAN: CHECKER, BLOCK: CHECKER, PEG: CHECKER, COIN: sound('coin', 1), FLAP, PORTRAIT: FLAP };

const CHIPS = sound('chips', 6);

// What is heard with what the game says
const SAID = { KNOCK: sound('knock', 1), BUST: sound('bust', 1), CHEER: sound('cheer', 1) };

// And as one is taken off a board, turned over on it or dropped into it
const TAKEN = sound('taken', 3);
const TURNED = sound('turned', 3);
const DROPPED = sound('dropped', 3);
const OVER = sound('game_over');

launch();

const line = new Line(changed);
let picked = null;
let chosen = null;
let reading = false;
// Whether this seat looks at what it keeps from whoever else may see the screen
let peeking = false;
// Which games are looked through in a vote
let medium = 'CARD';
let offered = {};
let made = null;
// From when each move offered can be clicked, by how it is written
let live = new Map();
// What the host showed last
let last = null;

const act = {
    join(name) {
        localStorage.setItem('name', name);
        sessionStorage.setItem('joined', name);
        line.join(name);
    },

    rejoin: () => act.join(sessionStorage.getItem('joined')),

    leave() {
        const { place, showing, parted } = line.state;
        const kept = showing && !showing.places ? '\n\nYour seat is kept until this game ends. To come back, join again.' : '';

        if (parted || !place || confirm(`Leave ${place.players[0]}'s table?${kept}`)) {
            sessionStorage.removeItem('joined');
            line.leave();
        }
    },

    play(move) {
        const from = line.state.showing.moves.find((offer) => covers(offer, move));
        // Kept back here and not from the offer, where the moves left would mean other things: a pile with two places to go, one
        if (!(live.get(JSON.stringify(from)) <= performance.now())) return;

        made = move;
        if (peeking) act.peek();
        // A score was chosen for the dice as they lay
        if (move.type === 'roll') chosen = null;
        line.play(move);
    },

    vote: (game, isFor) => line.vote(game, isFor),

    list(kind) {
        medium = kind;
        show();
    },

    touch(pile, position) {
        const now = offer();
        const swap = now.swap(pile, position);

        if (swap) act.play(swap);
        else picked = now.touch(pile, position);
        show();
    },

    lift(pile) {
        picked = offer().lift(pile);
        show();
    },

    choose(move) {
        chosen = move;
        show();
    },

    sort() {
        localStorage.setItem(`order:${line.state.place.game}`, order() === 'suit' ? 'rank' : 'suit');
        show();
    },

    peek() {
        peeking = !peeking;
        show();
    },

    read() {
        reading = !reading;
        show();
    },
};

function changed() {
    const { showing, returning } = line.state;
    const { match, offeredSince, moves, promptedSince = [], view } = showing && !returning ? showing : { moves: [] };

    if (match !== offered.match || offeredSince !== offered.offeredSince) {
        const before = match === offered.match ? live : new Map();
        const now = performance.now();
        const settle = view?.hasChoices === false ? 0 : SETTLE;
        const written = moves.map((move) => JSON.stringify(move));
        // The buttons beside a word that has gone may now be where it was, with a click meant for it on its way
        const areMoved = [...before.keys()].some((move) => JSON.parse(move).type === 'say' && !written.includes(move));

        live = new Map(moves.map((move, index) => {
            const held = (made && covers(move, made)) || (areMoved && move.type === 'say');

            return [written[index], held ? now + settle : (before.get(written[index]) ?? now + (promptedSince[index] == null ? settle : GLIMPSE))];
        }));
        offered = { match, offeredSince };
        made = null;
    }

    const dice = rolled(last, showing);
    if (showing && last?.match === showing.match) {
        const [were, are] = [last, showing].map(onBoard);
        const count = (cells) => [...cells.values()].flat().length;
        const isTurned = [...were].every(([pile, pieces]) => are.get(pile)?.length === pieces.length) && count(were) === count(are) && JSON.stringify([...were]) !== JSON.stringify([...are]);

        const isDropped = showing.view.piles.some(({ id, place, pieces }) => place?.shade === 'HOLES' && pieces.length > (were.get(keyOf(id))?.length ?? 0));

        if (isTurned) TURNED();
        else if (isDropped) DROPPED();
        else for (const [kind, heard] of Object.entries(MOVED)) if (lying(kind, last) !== lying(kind, showing)) heard();
        if (staked(last) !== staked(showing)) CHIPS();
        if (count(are) < count(were) && offBoard(showing) > offBoard(last)) TAKEN();
        if (showing.places && !last.places) OVER();
        if (JSON.stringify(last.view.notice) !== JSON.stringify(showing.view.notice)) SAID[showing.view.notice?.sound]?.();
    }
    // Nobody has asked to see what is dealt next
    if (!showing || last?.match !== showing.match || !hasSecrets(showing.view)) peeking = false;
    last = showing;
    show();
    roll(document.getElementById('page'), dice);
}

/** Where every piece of a kind lies, to tell whether one has moved. */
const lying = (of, { view }) => JSON.stringify(view.piles.filter(({ kind }) => kind === of).map(({ glow, chips, secret, ...pile }) => pile));

const staked = ({ view }) => JSON.stringify(view.piles.filter(({ chips }) => chips?.length).map(({ id, chips }) => [id, chips]));

const offBoard = ({ view }) => view.piles.filter(({ place }) => place?.type !== 'cell').flatMap(({ pieces }) => pieces).length;

const isHeardOtherwise = ({ isRolled, isHinged, isCard }) => isRolled || isHinged || isCard;

/** What lies on each cell of the board that holds anything, by its key, but for what is heard otherwise. */
const onBoard = ({ view }) => new Map(view.piles.filter((pile) => pile.place?.type === 'cell' && pile.pieces.length && !isHeardOtherwise(lookOf(pile))).map(({ id, pieces }) => [keyOf(id), pieces]));

/** Kept, since a page that shows none of a picture may let go of it. */
const sheets = {};

const hasSecrets = (view) => view.piles.some(({ secret }) => secret);

/** What the table shows, as this seat sees it while it peeks, or else without the moves that would tell of what it would see. If it has secrets, `isHidden` says whether they are. */
function seen() {
    const { showing } = line.state;
    if (!showing) return showing;

    const { view, moves } = showing;
    const isSecret = ({ type, from }) => type === 'play' && view.piles.some(({ id, secret }) => secret && keyOf(id) === keyOf(from));

    const isHidden = hasSecrets(view) ? !peeking : undefined;

    return peeking
        ? { ...showing, isHidden, view: { ...view, piles: view.piles.map((pile) => ({ ...pile, pieces: pile.secret ?? pile.pieces })) } }
        : { ...showing, isHidden, view: { ...view, facts: view.facts?.filter((fact) => !isHidden || !fact.isSecret) }, moves: moves.filter((move) => !isSecret(move)) };
}

function offer() {
    const showing = seen();

    return showing && new Offer(showing.view, line.state.returning ? [] : showing.moves, picked, chosen);
}

const order = () => localStorage.getItem(`order:${line.state.place?.game}`) ?? (line.state.showing?.view.bySuit ? 'suit' : 'rank');

function show() {
    const { place } = line.state;
    const showing = seen();
    const now = offer();

    picked = now?.pick ?? null;
    chosen = now?.score ?? now?.bid ?? null;
    Object.assign(document.documentElement.dataset, place?.look, { deck: showing?.view.deck ?? '', allFace: ALL_FACE.includes(showing?.view.deck) });
    const piles = showing?.view.piles ?? [];
    const hand = piles.find(({ id, layout }) => layout === 'SPREAD' && id.seat === place.seat);
    document.documentElement.dataset.besideHand = Boolean(hand) && deckOf(hand) in PRINTS;
    // Fetched before the first card of a deck is in play
    for (const deck of piles.map(deckOf)) if (deck in PRINTS) sheets[deck] ??= Object.assign(new Image(), { src: `${deck.toLowerCase()}.webp` });
    document.title = showing?.toAct.includes(place.seat) ? 'Your turn · Game Night' : 'Game Night';
    draw(document.getElementById('page'), { ...line.state, showing }, now, { reading, order: order(), medium }, act);
}

// Kept in the page, since a card that fetched its own would be blank until it came, and for good if it did not
document.body.insertAdjacentHTML('beforeend', await (await fetch('pictures.svg')).text());

// Another invite to the same home is to another table
addEventListener('hashchange', () => location.reload());

// A page loaded again goes back to the table it was at
if (sessionStorage.getItem('joined')) act.rejoin();
else show();

document.addEventListener('visibilitychange', () => {
    if (document.hidden && peeking) act.peek();
});
