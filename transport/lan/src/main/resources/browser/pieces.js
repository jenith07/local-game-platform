import { DEEDS } from './deeds.js';
import { h } from './dom.js';
import { keyOf } from './offer.js';

// Both in the order a hand is sorted by: suits black and red by turns, to be told apart. The last character asks for the suit as plain type and not as an emoji
export const SUITS = { CLUBS: '♣︎', DIAMONDS: '♦︎', SPADES: '♠︎', HEARTS: '♥︎' };
const RANKS = { TWO: '2', THREE: '3', FOUR: '4', FIVE: '5', SIX: '6', SEVEN: '7', EIGHT: '8', NINE: '9', TEN: '10', JACK: 'J', QUEEN: 'Q', KING: 'K', ACE: 'A', JOKER: '★︎' };
const PICTURED = ['JACK', 'QUEEN', 'KING', 'JOKER'];

// How far down a traditional card its marks are, from 0 for the highest to 1: in a column on each side, and in one in the middle
const SPOTS = {
    ACE: [[], [1 / 2]],
    TWO: [[], [0, 1]],
    THREE: [[], [0, 1 / 2, 1]],
    FOUR: [[0, 1], []],
    FIVE: [[0, 1], [1 / 2]],
    SIX: [[0, 1 / 2, 1], []],
    SEVEN: [[0, 1 / 2, 1], [1 / 4]],
    EIGHT: [[0, 1 / 2, 1], [1 / 4, 3 / 4]],
    NINE: [[0, 1 / 3, 2 / 3, 1], [1 / 2]],
    TEN: [[0, 1 / 3, 2 / 3, 1], [1 / 6, 5 / 6]],
};

const rank = (card) => Object.keys(card?.property ? DEEDS : RANKS).indexOf(card?.property ?? card?.rank);
const suit = (card) => Object.keys(SUITS).indexOf(card?.suit);
const isJoker = (card) => card?.rank === 'JOKER';

// As the app's CardSign, in the order a hand is sorted by: how it is said, and whether it has a number
const SIGNS = {
    NUMBER: { says: '', counts: true },
    LUCKY: { says: 'lucky ', counts: true },
    UNLUCKY: { says: 'unlucky ', counts: true },
    PLUS: { says: '+', counts: true },
    TIMES: { says: '×', counts: true },
    MINUS: { says: '−', counts: true },
    DIVIDE: { says: '÷', counts: true },
    SKIP: { says: 'skip' },
    REVERSE: { says: 'reverse' },
    WILD: { says: 'wild' },
    WILD_DRAW: { says: 'wild +', counts: true },
    FREEZE: { says: 'freeze' },
    FLIP: { says: 'flip ', counts: true },
    HEART: { says: 'second chance' },
    ONE_MORE: { says: 'just one more' },
    SWAP: { says: 'swap' },
    STEAL: { says: 'steal' },
    DISCARD: { says: 'discard' },
};
const COLORS = ['RED', 'YELLOW', 'GREEN', 'BLUE'];

const isColored = (card) => card?.type === 'colorcard';
const signed = ({ sign, number = 0 }) => Object.keys(SIGNS).indexOf(sign) * 100 + number;
const colorOf = ({ color }) => (color ? COLORS.indexOf(color) : COLORS.length);

const height = (card, acesLow) => (acesLow && card?.rank === 'ACE' ? -1 : rank(card));

// What a hand is sorted by
export const ORDERS = {
    rank: (card, acesLow) => (isColored(card) ? signed(card) * 5 + colorOf(card) : height(card, acesLow) * 4 + suit(card)),
    suit: (card, acesLow) => (isColored(card) ? colorOf(card) * 10000 + signed(card) : (isJoker(card) ? 52 : 0) + suit(card) * 13 + height(card, acesLow)),
};

/** What a hand can be sorted by, as its player would say it. */
export const orderWords = (hand) => (hand.pieces.some(isColored) ? { rank: 'number', suit: 'color' } : { rank: 'rank', suit: 'suit' });

const picture = (name) => h('svg', { class: 'picture' }, h('use', { href: `#${name}` }));

function storybookFace(card, symbol, corner) {
    const pictured = PICTURED.includes(card.rank);

    return [
        pictured && picture(card.rank),
        corner(''),
        symbol && h('span', { class: `pip ${pictured ? 'worn' : ''}` }, symbol),
        !pictured && corner('turned'),
    ];
}

function traditionalFace(card, symbol, corner) {
    if (isJoker(card)) {
        const word = (turned) => h('span', { class: `corner word ${turned}` }, ...[...'JOKER'].map((letter) => h('span', {}, letter)));

        return [h('svg', { class: 'picture jester', viewBox: '0 0 458 671' }, h('use', { href: '#JESTER' })), word(''), word('turned')];
    }

    return [marked(card.rank, card.suit, 17, 68), corner(''), corner('turned')].flat();
}

/** Someone's picture, or marks in columns so far `apart` from the middle and so `tall`, in hundredths. */
function marked(rank, suit, apart, tall) {
    const half = (turn) => h('use', { href: `#${rank}_${suit}`, transform: `rotate(${turn} 650 1000)` });
    if (PICTURED.includes(rank)) return [h('svg', { class: 'picture court', viewBox: '0 0 1300 2000', preserveAspectRatio: 'none' }, half(0), half(180))];

    const [sides, middle] = SPOTS[rank];
    const column = (across, down) => down.map((at) => h('span', { class: `spot ${at > 1 / 2 ? 'down' : ''} ${rank}`, style: `left: ${across}%; top: ${50 + tall * (at - 1 / 2)}%` }, SUITS[suit]));

    return [column(50 - apart, sides), column(50, middle), column(50 + apart, sides)].flat();
}

export const dieAt = ({ id }, position) => `${keyOf(id)}/${position}`;

export function drawSpots(count) {
    const pair = (x, y) => [[x, y], [-x, -y]];
    const spots = [
        count % 2 && [[0, 0]],
        count >= 2 && pair(1, -1),
        count >= 4 && pair(1, 1),
        count >= 6 && count <= 9 && pair(1, 0),
        count >= 8 && count <= 9 && pair(0, 1),
        count >= 10 && [...pair(1, 1 / 3), ...pair(-1, 1 / 3)],
        count >= 10 && count <= 11 && pair(0, 2 / 3),
        count === 12 && [...pair(0, 1), ...pair(0, 1 / 3)],
    ].filter(Boolean).flat();
    const [spread, r] = count > 6 ? [30, 7.2] : [26, 9.5];

    // Not elements of their own, which a browser would make a whole number of pixels, and no longer round
    return [h('svg', { class: 'spots', viewBox: '-50 -50 100 100' }, spots.map(([x, y]) => h('circle', { cx: spread * x, cy: spread * y, r })))];
}

/** A die that shows `face`, or with none one whose face is not seen. One to choose says whether it is `pressed`, and one on the table its `place` there. */
// At most so many stacks of this many chips are drawn, as in the app
const CHIPS = 10;
const STACKS = 4;

export const drawChips = (chips) => chips?.length > 0 && h('div', { class: 'chips' }, chips.slice(0, CHIPS).map((worth) => h('div', { class: `chip of-${worth}` })));

/** In stacks by color, side by side. */
export function drawStacks(chips = []) {
    const stacks = [...new Set(chips)].flatMap((worth) => {
        const alike = chips.filter((chip) => chip === worth);

        return alike.map((_, at) => at).filter((at) => at % CHIPS === 0).map((at) => drawChips(alike.slice(at, at + CHIPS)));
    }).slice(0, STACKS);

    return h('div', { class: 'stacks', style: `--stacks: ${stacks.length}` }, stacks);
}

export function drawDie(face, looks = '', { onclick, pressed, place } = {}) {
    // By which its roll is shown
    const rolled = { 'data-die': place, 'data-face': place && face };

    return h(onclick ? 'button' : 'div', { class: `card die ${face ? '' : 'back'} ${looks}`, onclick, 'aria-label': face ? `die showing ${face}` : 'hidden die', 'aria-pressed': pressed, ...rolled },
        face ? drawSpots(face) : '?',
    );
}

/** By which a piece's flight from pile to pile is followed, and known at both ends if its `face` is seen. */
const followed = (pile, face) => ({ 'data-pile': keyOf(pile.id), 'data-count': pile.pieces.length, 'data-face': face ?? undefined });

/** The decks with nothing in the corners of their cards, as the app's `Deck` has it. */
export const ALL_FACE = ['DECO', 'COURT'];

/** The decks of cards that are all picture, in the order of their columns in a file called after the deck, which ends with the back. */
export const PRINTS = {
    COURT: ['DUKE', 'ASSASSIN', 'CAPTAIN', 'AMBASSADOR', 'CONTESSA'],
};

function printed(deck, print) {
    const all = [...PRINTS[deck], undefined];

    return h('i', { class: 'picture', style: `background: url(${deck.toLowerCase()}.webp) ${pictureAt(all.indexOf(print), 0, all.length)} / ${all.length * 100}% 100%` });
}

/** Of a deck other than of playing cards, drawn with what the app's `symbolsOf` names. */
function drawDeckCard(pile, card, looks, onclick) {
    const { deck } = document.documentElement.dataset;
    const { print, sign = 'BACK', number = 0, color = '' } = card ?? {};
    const { says, counts } = SIGNS[sign] ?? {};
    const name = !card ? 'face-down card' : print?.toLowerCase() ?? `${color.toLowerCase()} ${says}${counts ? number : ''}`.trim();

    return h(onclick ? 'button' : 'div', { class: `card printed ${color} ${looks}`, onclick, 'aria-label': name, ...followed(pile, card && name) },
        PRINTS[deck] ? printed(deck, print) : [picture(`${deck}_${sign}${counts ? `_${number}` : ''}${color && sign.startsWith('WILD') ? '_NAMED' : ''}`), color && picture(`${deck}_${color}`)],
    );
}

/** As the app's DeedFace. */
function drawDeed(pile, position, looks = '', onclick = undefined) {
    const deed = DEEDS[pile.pieces[position]?.property];
    const symbol = (name) => h('svg', { viewBox: '0 0 100 100' }, h('use', { href: `#${name}` }));
    if (!deed) return h(onclick ? 'button' : 'div', { class: `card deed unseen ${looks}`, onclick, 'aria-label': 'face-down card', ...followed(pile) }, symbol('DEED'));

    const { title, heading, group, picture, rent, raises, terms } = deed;

    return h(onclick ? 'button' : 'div', { class: `card deed ${group} ${looks}`, onclick, 'aria-label': `${title}, ${group.replace('_', ' ').toLowerCase()}`, ...followed(pile, title) },
        h('span', { class: picture ? 'pictured' : 'band' }, picture ? symbol(picture) : h('small', {}, 'Title deed'), h('b', { style: `--size: ${Math.min(0.076, 1.12 / heading.length)}` }, heading)),
        h('span', { class: 'rent' }, rent),
        h('span', { class: 'raises' }, raises.map(([what, charge]) => h('span', {}, what, h('span', {}, charge)))),
        h('span', { class: 'terms' }, terms.map((term) => h('span', {}, term))),
    );
}

export function drawCard(pile, position, looks = '', onclick = undefined, faces = document.documentElement.dataset.faces) {
    const card = pile.pieces[position];
    if (document.documentElement.dataset.deck) return drawDeckCard(pile, card, looks, onclick);

    const joker = isJoker(card);
    const traditional = faces === 'TRADITIONAL';
    const symbol = card && !joker && SUITS[card.suit];
    const corner = (turned) => h('span', { class: `corner ${turned}` }, RANKS[card.rank], symbol && h('i', {}, symbol));
    const color = !card ? 'back' : card.suit === 'HEARTS' || card.suit === 'DIAMONDS' ? 'red' : '';
    const name = !card ? 'face-down card' : joker ? `${color || 'black'} joker` : `${card.rank} of ${card.suit}`.toLowerCase();

    return h(onclick ? 'button' : 'div', { class: `card ${color} ${traditional ? 'traditional' : ''} ${looks}`, onclick, 'aria-label': name, ...followed(pile, card && name) },
        card && (traditional ? traditionalFace : storybookFace)(card, symbol, corner),
    );
}

// As the app's OddDieFace
const isSpotted = (shape) => ['SMALL', 'MEDIUM', 'LARGE'].includes(shape);

function pokerFace(face) {
    const rank = Object.keys(RANKS).find((each) => RANKS[each] === face);
    const suit = { ACE: 'SPADES', TEN: 'DIAMONDS', NINE: 'CLUBS' }[rank] ?? 'HEARTS';

    return h('span', { class: 'face poker' }, marked(rank, suit, 22, 62), PICTURED.includes(rank) && ['', 'turned'].map((way) => h('i', { class: way }, face)));
}

function oddFace(shape, face) {
    if (isSpotted(shape)) return h('span', { class: 'face' }, drawSpots(Number(face)));
    if (/^[a-z]+$/.test(face)) return h('span', { class: 'face paint', style: `--paint: var(--${face})` });

    return h('span', { class: `face ${face.length > 1 ? 'long' : ''} ${/^[69]$/.test(face) && shape !== 'CUBE' ? 'underlined' : ''}` }, face);
}

function drawOddDie({ shape, color, face = '', ink }, looks, onclick, place) {
    const [made, word] = [shape, color].map((name) => name.toLowerCase());
    const name = isSpotted(shape) ? `${made} ${word} die` : shape === 'CUBE' ? `${word} die` : `${word} ${made}-sided die`;
    const dyes = `--made: var(--${word}); ${ink ? `--written: var(--${ink.toLowerCase()})` : ''}`;

    return h(onclick ? 'button' : 'div', { class: `card odd ${shape} ${color} ${looks}`, style: dyes, onclick, 'aria-label': face ? `${name} showing ${face}` : name, 'data-die': place, 'data-face': face || undefined },
        carved(`DIE_${isSpotted(shape) ? 'CUBE' : shape}`),
        face && (ink ? pokerFace(face) : oddFace(shape, face)),
    );
}

function drawTableDie(pile, position, looks = '', onclick = undefined) {
    const die = pile.pieces[position];
    const place = dieAt(pile, position);
    if (die?.type === 'oddDie') return drawOddDie(die, looks, onclick, place);

    return drawDie(die?.face, looks, { onclick, pressed: onclick && `${looks === 'picked'}`, place });
}

function drawDomino(pile, position, looks = '', onclick = undefined) {
    const tile = pile.pieces[position];
    const halves = tile && [tile.first, tile.second];

    return h(onclick ? 'button' : 'div', { class: `card domino ${tile ? '' : 'back'} ${looks}`, onclick, 'aria-label': tile ? `domino with ${halves.join(' and ')}` : 'hidden domino', ...followed(pile, tile && [...halves].sort().join('-')) },
        halves?.map((half) => h('span', { class: `half of-${half}` }, drawSpots(half))),
    );
}

/** A piece of a board game, which its cell is clicked for. */
function drawOnBoard(pile, position, looks, made, picture) {
    const face = LOOKS[pile.kind].spoken(pile.pieces[position]);

    return h('div', { class: `card man ${made} ${face} ${looks}`, ...followed(pile, face) }, picture);
}

const carved = (name) => h('svg', { viewBox: '0 0 100 100' }, h('use', { href: `#${name}` }));

function drawChecker(pile, position, looks = '') {
    const { crowned } = pile.pieces[position];

    return drawOnBoard(pile, position, looks, 'checker',
        crowned && h('svg', { class: 'crown', viewBox: '-50 -50 100 100' }, h('path', { d: 'M-30 26 -40 -20 -17 0 0 -34 17 0 40 -20 30 26Z' })));
}

function drawFlap(pile, position) {
    const { number, isUp } = pile.pieces[position];

    return h('div', { class: `card flap ${isUp ? '' : 'shut'}` }, `${number}`);
}

// In the order of their columns in pigs.webp
const POSES = { DOT: 'dot up', PLAIN: 'dot down', RAZORBACK: 'razorback', TROTTER: 'trotter', SNOUTER: 'snouter', JOWLER: 'leaning jowler' };

/** Where a picture is among so many `across` and `down`. */
export const pictureAt = (picture, across, down) => `${(picture % across) * 100 / (across - 1)}% ${(Math.floor(picture / across) % down) * 100 / (down - 1)}%`;

function drawPig(pile, position) {
    const { pose, isTurned, isTouching } = pile.pieces[position];

    return h('div', { class: `card pig ${isTurned ? 'turned' : ''} ${isTouching ? 'touching' : ''}`, role: 'img', 'aria-label': `pig: ${POSES[pose]}`, 'data-die': dieAt(pile, position), 'data-face': pose },
        h('i', { style: `background-position: ${pictureAt(Object.keys(POSES).indexOf(pose) + (isTurned ? 6 : 0), 6, 4)}` }),
    );
}

const drawMark = (pile, position, looks = '') => drawOnBoard(pile, position, looks, 'carved', carved(`MARK_${pile.pieces[position].sign}`));

const drawChessman = (pile, position, looks = '') => drawOnBoard(pile, position, looks, 'carved', carved(`MAN_${pile.pieces[position].role}`));

const drawBlock = (pile, position, looks = '') => drawOnBoard(pile, position, looks, 'block');

// In the order of their columns in orbs.webp
const DYES = ['RED', 'ORANGE', 'YELLOW', 'GREEN', 'BLUE', 'PURPLE', 'WHITE', 'BLACK'];

/** One that is not seen is under a lid. */
function drawOrb(pile, position, looks = '') {
    const { color, isMark } = pile.pieces[position] ?? {};

    return h('div', { class: `card man orb ${pile.kind} ${color ? '' : 'lid'} ${isMark ? 'mark' : ''} ${looks}`, style: `--dye: ${DYES.indexOf(color)}`, ...followed(pile, isMark ? `${color} mark` : color) });
}

// In the order of their columns in soldiers.webp, where the last is of a back
const ROLES = ['FLAG', 'SPY', 'SCOUT', 'MINER', 'SERGEANT', 'LIEUTENANT', 'CAPTAIN', 'MAJOR', 'COLONEL', 'GENERAL', 'MARSHAL', 'BOMB', undefined];

function drawSoldier(pile, position, looks = '') {
    const { color, role } = pile.pieces[position];

    return h('div', { class: `card man soldier ${color} ${looks}`, style: `--role: ${ROLES.indexOf(role)}`, ...followed(pile, `${color} ${role}`) });
}

/** One that stands in a frame is clicked by its cell, and others for themselves. */
function drawPortrait(pile, position, looks = '', onclick = undefined) {
    const { person, frame = 'loose', isUp = true } = pile.pieces[position] ?? {};

    return h(onclick ? 'button' : 'div', { class: `card portrait ${frame} ${isUp ? '' : 'down'} ${looks}`, onclick, 'aria-label': onclick && 'face-down card' },
        person && h('span', {}, h('svg', { viewBox: '0 0 100 110' }, h('use', { href: `#FACE_${person}` })), h('b', {}, person.toLowerCase())),
        !(person && isUp) && h('i', {}, '?'),
    );
}

/** As the app's HeadshotFace. */
function drawHeadshot(pile, position, looks = '', onclick = undefined) {
    const { picture, name, aside, traits } = pile.pieces[position] ?? {};
    const isSpace = name && traits === undefined;
    const longest = Math.max(...(traits ?? '').split('\n').map(({ length }) => length));

    return h(onclick ? 'button' : 'div', { class: `card headshot ${isSpace ? 'space' : ''} ${name ? '' : 'faceless'} ${aside ? 'told' : ''} ${looks}`, onclick, 'aria-label': onclick && (name ?? 'face-down card') },
        h('i', { style: name && `--picture: ${pictureAt(picture, 5, 4)}` }, !name && '?'),
        name && h('div', {}, h('b', { style: `--size: ${Math.min(.14, 1.6 / name.length)}` }, name), aside && h('small', {}, isSpace ? aside : `(${aside})`)),
        traits && h('span', { style: `--size: ${Math.min(.09, 1.6 / longest)}` }, traits),
    );
}

/** As the app's PhraseFace. Those printed around a board come from no pile. */
function drawPhrase(pile, position, looks = '', onclick = undefined) {
    const phrase = pile.pieces[position];
    const said = phrase && LOOKS.PHRASE.spoken(phrase);
    const longest = phrase && Math.max(...phrase.words.split(' ').map(({ length }) => length));

    return h(onclick ? 'button' : 'div', { class: `card phrase ${phrase ? '' : 'faceless'} ${looks}`, onclick, 'aria-label': said ?? 'face-down card', ...(pile.place?.shade !== 'PRINTED' && followed(pile, said)) },
        phrase ? h('span', {}, phrase.lead && h('small', {}, phrase.lead), h('b', { style: `--size: ${Math.min(.25, 1.4 / longest)}` }, phrase.words)) : h('i', {}, '?'),
    );
}

const drawToken = (pile, position, looks = '') => drawOnBoard(pile, position, looks, 'token', h('i', { style: `background-position: ${pictureAt(pile.pieces[position].picture, 6, 2)}` }));

/** As the app's PictureCardLook. */
function drawPictureCard(pile, position, looks = '', onclick = undefined) {
    const { picture, name } = pile.pieces[position] ?? {};
    // A word to a line, to be read in a hand
    const words = name?.replace(' ', '\n').split('\n');

    return h(onclick ? 'button' : 'div', { class: `card pictureCard ${name ? '' : 'unseen'} ${looks}`, onclick, 'aria-label': name ?? 'face-down card', ...followed(pile, name) },
        name && [h('b', { style: `--size: ${Math.min(.19, 1.65 / Math.max(...words.map(({ length }) => length)))}` }, words.join('\n')), h('i', { style: `background-position: ${pictureAt(picture, 7, 3)}` })],
    );
}

const drawCoin = (pile, position, looks = '', onclick = undefined) =>
    h(onclick ? 'button' : 'div', { class: `card coin ${looks}`, onclick, 'aria-label': 'coin', ...followed(pile, 'coin') }, carved('COIN'));

// How each kind of piece is shown, as the app's `PieceLook` has it, and how style.css knows a pile of them
export const LOOKS = {
    CARD: { called: 'Cards', draw: drawCard, pile: '', isCard: true, pick: 'Pick cards', isSorted: true },
    DEED: { called: 'Cards', draw: drawDeed, pile: 'deeds', isCard: true, pick: 'Pick cards' },
    DIE: { called: 'Dice', draw: drawTableDie, pile: 'dice', isRolled: true, pick: 'Pick a die', spoken: ({ face }) => `${face}` },
    DOMINO: { called: 'Dominoes', draw: drawDomino, pile: 'dominoes', pick: 'Pick a tile' },
    CHECKER: { called: 'Board', draw: drawChecker, pile: '', pick: 'Click a checker', turn: 'Click the ones to flip', spoken: ({ color, crowned, under }) => [color, crowned && 'king', under && 'disc'].filter(Boolean).join(' ') },
    MARK: { called: 'Board', draw: drawMark, pile: '', spoken: ({ sign }) => sign },
    CHESSMAN: { called: 'Board', draw: drawChessman, pile: '', pick: 'Click a piece', spoken: ({ color, role }) => `${color} ${role}` },
    BLOCK: { called: 'Board', draw: drawBlock, pile: '', pick: 'Click a block', spoken: ({ color }) => `${color === 'WHITE' ? 'light' : 'dark'} block` },
    FLAP: { called: 'Tiles', draw: drawFlap, pile: '', isHinged: true, turn: 'Click tiles to flip them', spoken: ({ isUp }) => (isUp ? 'up' : 'shut') },
    PORTRAIT: { called: 'Board', draw: drawPortrait, pile: '', isHinged: true, pick: 'Click a face', spoken: ({ person, isUp = true }) => (isUp ? person.toLowerCase() : 'flipped down') },
    HEADSHOT: { called: 'Board', draw: drawHeadshot, pile: '', isCard: true, pick: 'Click a face', spoken: ({ name }) => name },
    PHRASE: { called: 'Cards', draw: drawPhrase, pile: 'phrases', isCard: true, pick: 'Pick a card', spoken: ({ lead = '', words }) => `${lead} ${words}`.trim() },
    TOKEN: { called: 'Board', draw: drawToken, pile: '', pick: 'Click a piece', spoken: ({ name }) => name },
    PICTURE_CARD: { called: 'Cards', draw: drawPictureCard, pile: 'pictureCards', isCard: true, aspect: 1.5, pick: 'Pick a card', spoken: ({ name }) => name },
    COIN: { called: 'Cards', draw: drawCoin, pile: 'coins' },
    GEM: { called: 'Board', draw: drawOrb, pile: '', pick: 'Click a piece', spoken: ({ color }) => `${color} stone` },
    MARBLE: { called: 'Board', draw: drawOrb, pile: '', pick: 'Click a piece', spoken: ({ color }) => `${color} marble` },
    PIN: { called: 'Board', draw: drawOrb, pile: '', pick: 'Click a piece', spoken: ({ color }) => `${color} peg` },
    STONE: { called: 'Board', draw: drawOrb, pile: '', pick: 'Click a piece', spoken: ({ color, isMark }) => `${color} ${isMark ? 'mark' : 'stone'}` },
    SOLDIER: { called: 'Board', draw: drawSoldier, pile: '', pick: 'Click a piece', spoken: ({ color, role = 'piece' }) => `${color} ${role}` },
    PIG: { called: 'Dice', draw: drawPig, pile: 'dice', isRolled: true },
    // Drawn by its board
    PEG: { called: 'Board', pile: '' },
};

export const lookOf = ({ kind = 'CARD' }) => LOOKS[kind];

export const drawPiece = (pile, position, looks = '', ...how) => lookOf(pile).draw(pile, position, pile.faded?.includes(position) ? `${looks} dim` : looks, ...how);
