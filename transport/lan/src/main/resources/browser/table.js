import { REACH, chained } from './chain.js';
import { h } from './dom.js';
import { keyboard, typedLine } from './keyboard.js';
import { bidOn, isNamed, keyOf } from './offer.js';
import { paper } from './paper.js';
import { pegBoard } from './pegs.js';
import { LOOKS, ORDERS, PRINTS, SUITS, drawCard, drawChips, drawDie, drawPiece, drawStacks, lookOf, orderWords } from './pieces.js';
import { slanted } from './slant.js';
import { letterTray } from './tray.js';

const PLACES = ['1st', '2nd', '3rd'];

// How far apart the cards of a row lie in the crowded middle of the table, in card widths, as in style.css
const CLOSE = .45;

// A hand whose cards are not seen is drawn as at most this many backs
const FAN = 10;

// How the upper of two fives lies on the lower by how many marks of it show, as the app's ScoreCards has it: so far right and down, and turned
const COVERS = [[0, 0, 0], [.225, .135, 30], [0, .26, 90], [0, .74, 90], [.7, .74, 90], [.8, 0, 0]];
const FIVE = 5;

// How far off its pile's middle each card of a heap lies, in card widths, as in the app's TablePlan, and the room they take
const LEANS = [.1, -.3, .3, -.1];
const HEAP = 1.9;

// The most that are drawn of pieces that lie loose, as there
const LOOSE = 12;
const lean = (pile, position) => (pile.layout === 'HEAP' && position !== undefined ? `--lean: ${LEANS[position % LEANS.length]}` : undefined);

// How many spaces the boards that are printed all over have, as the app's PrintedBoard, and how tall a card to choose is there, in spaces
const PRINTED = { MANSION: { columns: 24, rows: 25 } };
const CHOICE = 1.56;

// Which way one pile lies from another: so far to the right and so far down
const DIRECTIONS = { UP: [0, -1], UP_RIGHT: [1, -1], RIGHT: [1, 0], DOWN_RIGHT: [1, 1], DOWN: [0, 1], DOWN_LEFT: [-1, 1], LEFT: [-1, 0], UP_LEFT: [-1, -1] };

// How tall a card is, how much of one shows from under the next in a pile around another, and how far that pile is from it, in card widths
const ASPECT = 1.4;
const PEEK = .36;
const APART = .12;

// Piles around another are squeezed before their cards are narrower than this many pixels, but no shorter than so many cards
const READABLE = 40;
const SHORTEST = 3;

// With its suits as plain type and not as emoji
const plain = (text) => text?.replace(/[♣♦♥♠]/g, '$&\uFE0E');

export const isWide = matchMedia('(orientation: landscape)');

// The boards that are pictures, by the shade of their cells
const PICTURED = { PIT: 'painted pits', PEGHOLE: 'painted pegholes' };

/** Where one of a heap lies in a hollow, which may be a long one, from the middle of it to its edge, as the app's PicturedBoard has it. */
function strewn(index, { column, row, columns, rows }) {
    const layer = columns + rows > 2 ? 16 : 7;
    const out = Math.sqrt((layer - index % layer - .3) / layer) * .8;
    const turn = 2.4 * index + Math.floor(index / layer) + column * 3 + row;

    return { x: out * Math.cos(turn), y: out * Math.sin(turn) };
}

const isHand = (pile) => pile.layout === 'SPREAD' && pile.id.seat !== undefined;
const placeOf = (pile) => pile.place?.type ?? 'seat';
const listed = (names, type) => new Intl.ListFormat('en', { type }).format(names);

/** Which of a row's cards lies in each place along it, with none where one has left a gap. */
function alongRow(positions, gaps = []) {
    const left = [...positions];

    return Array.from({ length: positions.length + gaps.length }, (_, place) => (gaps.includes(place) ? undefined : left.shift()));
}

/** A side's points, on two fives, over what it is called. */
function scoreCards({ side, points }, called) {
    const shown = Math.min(Math.max(points, 0), 2 * FIVE);
    const [right, down, turn] = COVERS[shown > FIVE ? shown - FIVE : shown];
    const [under, over] = (side.includes(0) ? ['DIAMONDS', 'HEARTS'] : ['CLUBS', 'SPADES']).map((suit) => ({ rank: 'FIVE', suit }));
    const pile = { id: { name: `score ${called}` }, pieces: [under, shown > FIVE ? over : null] };
    const five = (position, part, turned) =>
        h('div', { style: `--x: ${right * part}; --y: ${down * part}; --turn: ${turned}` }, drawCard(pile, position, '', undefined, 'TRADITIONAL'));

    return h('div', { class: 'score' }, h('div', { class: 'fives', 'aria-hidden': 'true' }, five(0, -.5, 0), five(1, .5, turn)), h('small', {}, `${called} ${points}`));
}

const emptyPlace = (looks = '', onclick = undefined) => h(onclick ? 'button' : 'div', { class: `card empty ${looks}`, onclick, 'aria-label': 'empty place' });

/** How a pile around another lies, in card widths from its middle. The app's `Spoke` has why each thing is as it is. */
function spoke({ pieces, place }, most) {
    const [right, down] = DIRECTIONS[place.direction];
    const [x, y] = [right, down].map((part) => part / Math.hypot(right, down));
    const length = ASPECT + PEEK * (Math.max(Math.min(pieces.length, most), 1) - 1);
    const start = !right ? ASPECT / 2 + APART : !down ? .5 + APART : .5 + Math.SQRT2 * (.5 + APART);
    const middle = start + length / 2;

    return {
        x: x * middle,
        y: y * middle,
        turn: Math.atan2(x, -y) * 180 / Math.PI - 180,
        width: Math.abs(y) + Math.abs(x) * length,
        height: Math.abs(x) + Math.abs(y) * length,
        step: (length - ASPECT - PEEK) / Math.max(pieces.length - 2, 1),
    };
}

/** How a pile and those `around` it lie, none longer than `most` cards make it, and the room that takes. */
function laid(around, most) {
    const lies = [{ x: 0, y: 0, turn: 0, width: 1, height: ASPECT }, ...around.map((pile) => spoke(pile, most))];
    const reach = (way) => Math.max(...lies.map(way));

    return { lies, room: { left: reach(({ x, width }) => width / 2 - x), right: reach(({ x, width }) => width / 2 + x), up: reach(({ y, height }) => height / 2 - y), down: reach(({ y, height }) => height / 2 + y) } };
}

/** Whether there is room for cards that can be read, as style.css has it. */
const isReadable = ({ room: { left, right, up, down } }) => Math.min((innerWidth - 40) / (left + right), (.71 * innerHeight - 250) / (up + down)) >= READABLE;

/** How wide each piece of a pile is, side by side in rows in a cell so `wide` and `tall`, as the app's Board has it. */
function inRows({ layout, pieces }, { isCard, aspect = 1 }, wide, tall) {
    const count = layout === 'SPREAD' ? Math.max(pieces.length, 1) : 1;
    const widest = (across) => Math.min(wide / across, tall / (Math.ceil(count / across) * aspect));

    return Math.min(Math.max(...Array.from({ length: count }, (_, at) => widest(at + 1))), isCard ? Infinity : 2);
}

const style = (values) => Object.entries(values).map(([name, value]) => `--${name}: ${value}`).join('; ');

/** Any game's table, with this seat nearest and the others across from it, its hand sorted by `order`, and its notebook open if there are `notes`. */
export function table({ place, showing, returning }, offer, { order, notes }, act) {
    const { view, isHidden } = showing;
    const seats = place.players.map((name, seat) => ({ seat, name, toAct: showing.toAct.includes(seat), away: place.away?.includes(seat) }));
    const near = seats[place.seat];
    const far = [...seats.slice(place.seat + 1), ...seats.slice(0, place.seat)];
    const covers = new Map(view.piles.filter((pile) => placeOf(pile) === 'over').map((pile) => [keyOf(pile.place.pile), pile]));
    const hand = view.piles.find((pile) => isHand(pile) && pile.id.seat === near.seat);

    // Chains with nothing to go out from, each in a row with the seat that owns it
    const lanes = view.piles.filter((pile) => pile.layout === 'CHAIN' && placeOf(pile) === 'seat');

    const pilesOf = (seat, where) => view.piles.filter((pile) => pile.id.seat === seat && pile.layout !== 'ASIDE' && pile !== hand && !lanes.includes(pile) && where.includes(placeOf(pile)));

    /** What the game says, with players' names for the seats it speaks of. */
    const named = (words) => words?.replace(/\{(\d+)\}/g, (_, seat) => place.players[seat] ?? '');

    const isCell = (key) => view.piles.some((pile) => placeOf(pile) === 'cell' && keyOf(pile.id) === key);

    const pileAt = (id) => view.piles.find((pile) => keyOf(pile.id) === keyOf(id));

    /** How a card of a pile looks and what clicking it does. A pile that a pick can go to is clicked for that, even one to pick from. */
    function touch(pile, position) {
        const key = keyOf(pile.id);
        const move = offer.touches.get(key);

        if (isHidden && pile.secret) return ['whole', act.peek];
        // Their name alone is ringed
        if (move) return [move.type === 'point' ? 'whole' : 'whole can', () => act.play(move)];
        if (offer.lifts.has(key)) return [offer.pick?.from === key ? 'whole picked' : 'whole can', () => act.lift(key)];
        if (!offer.sources.has(key)) return [];

        const looks = offer.isPicked(key, position) ? 'picked' : offer.canPlay(key, position) ? 'can' : 'dim';
        return [looks, offer.canTouch(key, position) ? () => act.touch(key, position) : undefined];
    }

    const isFanned = (pile) => isHand(pile) && pile !== hand && pile.pieces.every((card) => !card);

    /** A pile where it lies, under any that lies over it. */
    function spot(pile) {
        const over = covers.get(keyOf(pile.id));
        // With nothing yet over it, it is clicked for both
        const clicked = over?.pieces.length === 0 && offer.touches.has(keyOf(over.id)) ? over : pile;
        if (!pile.pieces.length && placeOf(pile) === 'middle' && !touch(clicked).length) return null;

        const { pile: kind } = lookOf(pile);
        const stacked = pile.layout === 'STACK';
        const isLoose = pile.layout === 'LOOSE';
        const fanned = isFanned(pile);
        const by = (position) => ORDERS[order](pile.pieces[position], view.acesLow);
        const all = [...pile.pieces.keys()];
        const shown = isLoose ? all.slice(-LOOSE) : stacked ? all.slice(-1) : pile.layout === 'HEAP' ? all.slice(-LEANS.length) : fanned ? all.slice(0, FAN) : isHand(pile) ? all.sort((a, b) => by(a) - by(b)) : all;
        const lower = alongRow(shown, pile.gaps);
        const upper = over ? alongRow([...over.pieces.keys()], over.gaps) : [];
        const slots = Array.from({ length: Math.max(lower.length, upper.length, 1) }, (_, place) => h('div', { class: 'slot', 'data-place': place, style: lean(pile, lower[place]) },
            lower[place] !== undefined ? drawPiece(pile, lower[place], ...touch(clicked, lower[place])) : !pile.gaps?.includes(place) && emptyPlace(...(pile.label || touch(clicked).length ? touch(clicked) : ['unnamed'])),
            upper[place] !== undefined && drawPiece(over, upper[place], ...touch(over, upper[place])),
            pile.counts?.[lower[place]] > 1 && h('b', {}, `${pile.counts[lower[place]]}`),
        ));

        // Only a place for chips, as a pot is
        const isForChips = stacked && !pile.label && !pile.pieces.length;
        // As of a bid
        const isCountedBeside = pile.pieces[0]?.type === 'die';

        return h('div', { class: `pile ${pile.layout.toLowerCase()} ${kind} ${fanned ? 'fanned' : ''} ${over ? 'covered' : ''} ${isForChips ? 'for-chips' : ''}`, ...(isForChips && { 'data-purse': keyOf(pile.id), 'data-chips': pile.chips?.join(' ') ?? '' }), style: style({ count: slots.length }) },
            h('div', { class: `cards ${pile.pieces.length > 1 && !isCountedBeside ? 'deep' : ''}`, 'data-tally': isLoose && !isNamed(pile) && pile.pieces.length ? `${pile.pieces.length}` : pile.tally }, isCountedBeside && stacked && pile.pieces.length > 0 && h('strong', {}, `${pile.pieces.length} ×`), slots),
            (isNamed(pile) || (fanned && pile.label)) && h('small', {}, isCountedBeside ? pile.label : `${pile.label} ${pile.pieces.length > (fanned ? 0 : 1) ? pile.pieces.length : ''}`),
            isForChips ? drawStacks(pile.chips) : drawChips(pile.chips),
        );
    }

    /** A row with a seat, what it holds and how its chain ends, or with a chain that is nobody's. What it holds once that is turned up takes the chain's place. */
    function lane(chain) {
        const seat = seats[chain.id.seat];
        const held = seat && seat !== near ? pilesOf(seat.seat, ['seat']) : [];
        const isTurnedUp = held.some((pile) => !isFanned(pile) && pile.pieces.length);
        const [looks = '', onclick] = touch(chain);
        const tiles = chain.pieces.map((_, position) => h('span', {}, drawPiece(chain, position)));

        return h('div', { class: 'lane' },
            seat ? seatName(seat) : h('div', { class: 'name' }, h('span', {}, chain.label)),
            h('div', { class: isTurnedUp ? 'turned-up' : 'held' }, isTurnedUp ? group(held) : held.filter(isFanned).flatMap((pile) => [spot(pile), h('small', {}, pile.pieces.length)])),
            !isTurnedUp && h('button', { class: `track ${looks}`, onclick, disabled: !onclick, 'aria-label': onclick && `${seat?.name ?? ''} ${chain.label}`.trim() }, drawChips(chain.chips), tiles),
        );
    }

    /** The far seats' in turn, then any that is nobody's, then this one's. */
    const inLanes = () => [...far.map(({ seat }) => seat), undefined, near.seat].flatMap((seat) => lanes.filter(({ id }) => id.seat === seat)).map(lane);

    /** A domino with the chains that go out from it. Any of a chain's dominoes is clicked for all of it. */
    function chains(pile, around) {
        const tiles = around.flatMap((chain) => chained(chain).map((lies, position) => ({ chain, position, ...lies })));
        const reach = (way) => Math.max(1, ...tiles.map(({ y, turn }) => way * y + (turn % 180 ? .5 : 1)));
        const room = { left: REACH, right: REACH, up: reach(-1), down: reach(1) };

        function tile({ chain, position, x, y, turn }) {
            const [looks, onclick] = touch(chain, position);
            const drawn = chain.pieces.length ? drawPiece(chain, position, position === chain.pieces.length - 1 ? looks : '', onclick) : onclick && emptyPlace(looks, onclick);

            return drawn && h('div', { style: style({ x, y, turn }) }, drawn);
        }

        return h('div', { class: 'wheel chains dominoes', style: style(room) }, h('div', { style: style({ x: 0, y: 0, turn: 0 }) }, spot(pile)), tiles.map(tile));
    }

    /** The board, if there is one, with each pile in its cell. All of a cell is clicked for the only piece that moves. */
    function board() {
        const upright = view.piles.filter((pile) => placeOf(pile) === 'cell').map((pile) => ({ ...pile, place: { shade: 'PLAIN', rows: 1, columns: 1, part: 0, ...pile.place } }));
        if (!upright.length) return null;

        // A long narrow one lies on its side where there is more room for it
        const isTurned = upright[0].place.shade === 'PIT' && isWide.matches;
        const across = Math.max(...upright.map(({ place }) => place.column + place.columns));
        const turn = ({ row, column, rows: tall, columns: wide, ...place }) => ({ ...place, row: across - column - wide, column: row, rows: wide, columns: tall });
        // The farthest first, for what stands nearer to be in front of it
        const cells = upright.map((pile) => (isTurned ? { ...pile, place: turn(pile.place) } : pile)).sort((a, b) => a.place.row - b.place.row);

        const isChoosing = cells.some(({ place }) => place.shade === 'CHOICE');
        const printed = !isChoosing && PRINTED[view.board];
        const rows = printed ? printed.rows : Math.max(...cells.map(({ place }) => place.row + place.rows));
        const columns = printed ? printed.columns : Math.max(...cells.map(({ place }) => place.column + place.columns));
        const isLong = cells.some(({ layout, place }) => layout === 'COLUMN' && place.rows === 1);
        const slant = cells.some(({ place }) => place.shade === 'SHEET') ? slanted(columns, rows) : null;

        const partAt = (across, down) => cells.find(({ place: { row, column, rows: tall, columns: wide } }) => across >= column && across < column + wide && down >= row && down < row + tall)?.place.part;

        function cell(pile) {
            const { row, column, shade, rows: tall, columns: wide, part } = pile.place;
            if (pile.layout === 'ROW') return h('div', { class: 'cell lined', style: `grid-area: ${row + 1} / 1 / auto / -1` }, spot(pile));

            const isDotted = shade === 'FELT' && [2, columns - 2].includes(column) && [2, rows - 2].includes(row);
            const lines = `${column && partAt(column - 1, row) !== part ? 'line-left' : ''} ${row && partAt(column, row - 1) !== part ? 'line-top' : ''}`;
            const last = pile.pieces.length - 1;
            const moves = pile.pieces.findLastIndex((_, position) => offer.canPlay(keyOf(pile.id), position));
            const top = moves < 0 ? last : moves;
            const [looks = '', onclick] = touch(pile, top);
            const isBare = isChoosing || shade === 'BARE';
            const look = lookOf(pile);
            const spoken = (piece) => (piece ? look.spoken(piece) : 'face down');
            const isWhole = looks.startsWith('whole');
            const isUpright = shade === 'HOLES';
            const isMarquee = shade === 'MARQUEE';
            const shown = [...pile.pieces.keys()].slice(look.isCard && pile.layout === 'STACK' ? -1 : 0);
            const isHeap = pile.layout === 'HEAP';
            const glow = (position) => pile.glow?.[position]?.toLowerCase() ?? '';
            const marked = `cell ${pile.layout.toLowerCase()} ${slant ? '' : isBare ? 'bare' : shade.toLowerCase()} ${isUpright ? '' : glow(0)} ${row + tall <= rows / 2 ? '' : 'near-edge'} ${lines} ${isBare && !look.isCard && wide * tall === 1 ? 'small' : ''} ${isWhole ? looks : ''}`;
            const held = !pile.pieces.length ? 'empty' : isHeap ? `${last + 1}` : pile.layout === 'SPREAD' ? listed(pile.pieces.map(spoken)) : `${last ? `${last + 1} ` : ''}${spoken(pile.pieces[last])}`.toLowerCase();
            const whose = pile.id.seat === undefined ? '' : pile.id.seat === near.seat ? 'your ' : `${seats[pile.id.seat].name}'s `;
            const lies = `--column: ${column}; --wide: ${wide}; ${isBare ? `--each: ${inRows(pile, look, wide, tall * (printed ? 1 : CHOICE))}; ` : ''}${slant ? style(slant.lies(pile.place, pile.pieces.length)) : `grid-area: ${row + 1} / ${column + 1} / span ${tall} / span ${wide}`}`;
            // Clear of the frame around the middle
            const clear = isMarquee ? `; padding: ${[row === 1, column + wide === columns - 1, row + tall === rows - 1, column === 1].map((isAtEdge) => `calc(var(--card) * ${isAtEdge ? .27 : 0})`).join(' ')}` : '';

            return h(onclick ? 'button' : 'div', { class: marked, style: lies + clear, onclick, 'aria-label': [whose + pile.label, held].filter(Boolean).join(', ') },
                isDotted && h('i', { class: 'dot' }),
                isMarquee && !shown.length && h('b', { style: `--letters: ${pile.label.length}` }, pile.label),
                shown.map((position) => h('div', { class: `slot ${isUpright ? glow(position) : ''}`, style: isHeap ? style(strewn(position, pile.place)) : `--at: ${position}` }, drawPiece(pile, position, position === top && !isWhole && looks !== 'dim' ? looks : ''))),
                isHeap && shown.length > 1 && h('b', {}, `${shown.length}`));
        }

        const sort = printed ? `printed ${view.board.toLowerCase()}` : isChoosing ? 'choices' : slant ? 'slanted' : PICTURED[cells[0].place.shade] ?? (isLong ? 'long' : cells.some(({ kind }) => kind === 'FLAP') ? 'box' : cells.some(({ place }) => place.shade.endsWith('_TRAY')) ? 'tray' : cells.some(({ place }) => place.shade === 'MARQUEE') ? 'poster' : 'squares');

        return h('div', { class: `board ${sort} ${isTurned ? 'turned' : ''}`, style: style({ columns, rows, ...slant?.size }) }, slant?.sheet(cells), cells.map(cell));
    }

    /** A pile with those around it, if any. */
    function wheel(pile) {
        const around = view.piles.filter((other) => placeOf(other) === 'around' && keyOf(other.place.pile) === keyOf(pile.id));
        if (!around.length) return spot(pile);
        if (around.some(({ layout }) => layout === 'CHAIN')) return chains(pile, around);

        let most = Math.max(...around.map(({ pieces }) => pieces.length));
        while (most > SHORTEST && !isReadable(laid(around, most))) most -= 1;
        const { lies, room } = laid(around, most);

        return h('div', { class: 'wheel', style: style(room) }, [pile, ...around].map((each, at) => h('div', { style: style(lies[at]) }, spot(each))));
    }

    const group = (piles, looks = '') => piles.length > 0 && h('div', { class: `group ${looks}` }, piles.map(wheel));

    /** Everyone's piles, and those of one owner together, over one name. */
    function inMiddle(piles) {
        const whose = (pile) => pile.place?.seat;
        const owned = (seat) => {
            const theirs = piles.filter((pile) => whose(pile) === seat);

            return h('div', { class: 'owned' }, group(theirs), !theirs.some(isNamed) && h('small', {}, place.players[seat]));
        };

        return piles.length > 0 && h('div', { class: 'group' }, piles.map((pile, at) =>
            (whose(pile) === undefined ? wheel(pile) : piles.findIndex((other) => whose(other) === whose(pile)) === at && owned(whose(pile)))));
    }

    /** What the table keeps that no pile shows: for a seat, or with none for everyone. */
    function factsOf(seat) {
        const facts = (view.facts ?? []).filter(({ seats: whose = [] }) => (seat === undefined ? !whose.length : whose.includes(seat)));

        return named(facts.map(({ label, value }) => (value ? `${label} ${value}` : label)).join(' · '));
    }

    function seatName({ seat, name, toAct, away }) {
        const facts = factsOf(seat);

        const partner = view.partners?.includes(seat);

        const point = offer.points.get(seat);

        return h(point ? 'button' : 'div', { class: `name ${toAct ? 'to-act' : ''} ${away ? 'away' : ''} ${partner ? 'partner' : ''}`, onclick: point && (() => act.play(point)) },
            h('span', {}, name), away && h('small', {}, 'Offline'), partner && h('small', {}, 'Partner'), facts && h('small', {}, facts));
    }

    function hint() {
        const away = seats.filter((seat) => seat.toAct && seat.away).map((seat) => seat.name);
        const slow = seats.filter((seat) => seat.toAct && !seat.away).map((seat) => seat.name);

        const touchesPiles = offer.touchesPiles && !offer.pick;

        if (returning) return 'Reconnecting…';
        if (near.toAct && isHidden && !offer.says.length) return 'Peek to pick a card';
        if (near.toAct && view.ask) return named(view.ask);
        if (offer.ready.size > 1 || [...offer.ready.keys()].some((key) => isCell(key))) return 'Click where it goes';
        if (offer.score) return '';
        if (near.toAct && offer.scores.size) return offer.keeps ? 'Click dice to keep, or a line to score on' : 'Click a line to score on';
        if (offer.points.size) return 'Click a player';
        if (offer.sources.size) return offer.ready.size ? '' : touchesPiles ? 'Pick cards or click a pile' : lookOf(view.piles.find(({ id }) => offer.sources.has(keyOf(id)))).pick;
        const turn = LOOKS[view.piles.find(({ id }) => offer.touches.has(keyOf(id)))?.kind]?.turn;
        if (near.toAct && offer.turns.length && turn) return turn;
        if (near.toAct && offer.turns.length) return offer.turns.every(Boolean) ? `Click ${listed(offer.turns, 'disjunction')}` : 'Click a pile';
        const choice = view.piles.find((pile) => isCell(keyOf(pile.id)) && offer.touches.get(keyOf(pile.id))?.type === 'take');
        if (near.toAct && choice) return lookOf(choice).pick;
        if (near.toAct) return touchesPiles ? 'Click a pile' : 'Your turn';
        return [away.length && `${listed(away)} ${away.length > 1 ? 'are' : 'is'} offline`, slow.length && `Waiting on ${listed(slow)}`].filter(Boolean).join('. ');
    }

    /** A choice of one of the bids there are, by its count and by its face. */
    function bidder() {
        const { bid } = offer.bid;

        function step(sign, words, by) {
            const next = offer.nearest(bid.count + by, bid);

            return h('button', { 'aria-label': words, onclick: () => act.choose(next), ...(next === offer.bid && { disabled: '' }) }, sign);
        }

        function kind(each) {
            const { face, suit } = each;
            const pressed = `${bidOn(each) === bidOn(bid)}`;
            const looks = pressed === 'true' ? 'chosen' : '';
            const onclick = () => act.choose(offer.nearest(bid.count, each));

            return face ? drawDie(face, looks, { onclick, pressed })
                : h('button', { class: `trump ${suit} ${looks}`, onclick, 'aria-pressed': pressed, 'aria-label': suit?.toLowerCase() ?? 'no trump' }, SUITS[suit] ?? 'NT');
        }

        return h('div', { class: 'bidder' },
            step('−', 'Fewer', -1), h('strong', { 'aria-live': 'polite' }, `${bid.count}`), step('+', 'More', 1),
            offer.bidKinds.map(kind),
        );
    }

    /** What every seat has scored, with what each line would be worth to this one penciled in, or what it knows, with what it has `marked` itself where it knows nothing. */
    function scoreSheet(sheet, marked = null) {
        const columns = [near, ...far];

        function line({ label, marks, sum }) {
            const score = offer.scores.get(label);
            const chosen = score && score === offer.score;
            const noted = (seat, name) => h('td', {}, h('button', { class: 'penciled', 'aria-label': `${label}, ${name} ${marked[`${label}:${seat}`] ?? ''}`.trim(), onclick: () => act.mark(label, seat) }, marked[`${label}:${seat}`]));
            const cells = columns.map(({ seat, name }) => (score && seat === near.seat ? h('td', { class: 'penciled' }, `${score.points}`) : marked && !sum && !marks[seat] ? noted(seat, name) : h('td', { class: /[♦♥]/.test(marks[seat]) ? 'red' : '' }, plain(marks[seat]))));

            return h('tr', { class: `${sum ? 'sum' : ''} ${chosen ? 'chosen' : score ? 'can' : ''}`, onclick: score && (() => act.choose(chosen ? null : score)) },
                // A click on it is one on its line
                h('th', {}, score ? h('button', { 'aria-pressed': `${Boolean(chosen)}` }, label) : label), cells);
        }

        return h('table', { class: 'scores', style: `--lines: ${sheet.lines.length + 1}` },
            h('tr', {}, h('th', {}), columns.map(({ name, toAct, away }) => h('td', { class: `${toAct ? 'to-act' : ''} ${away ? 'penciled' : ''}` }, name))),
            sheet.lines.map(line),
        );
    }

    function buttons() {
        const lesser = offer.sources.size || offer.bid || offer.write || view.hasKeyboard ? '' : 'main';
        const button = (words, move, looks = 'main') => h('button', { class: looks, onclick: () => act.play(move) }, words);
        const called = (id) => pileAt(id)?.label.toLowerCase() ?? '';

        function playing({ from, to, word }) {
            if (word) return named(word);
            if (placeOf(pileAt(to)) === 'middle') return 'Play';
            if (to.seat === near.seat && from.seat === near.seat) return `Lay ${called(to)}`;

            const where = to.seat === undefined || to.seat === near.seat ? isNamed(pileAt(to)) && called(to) : place.players[to.seat];
            return where ? `Play to ${where}` : 'Play';
        }

        // A pick with several places to go is played by clicking one of them
        const [play, ...others] = offer.ready.values();

        return [
            offer.pressed.map((take) => button(named(take.word) ?? `${take.to.seat === undefined ? 'Move' : 'Take'} ${called(take.from)}`, take, lesser)),
            offer.says.map((say) => button(named(say.word), say, say.color ? `dyed ${say.color}` : lesser)),
            offer.bid && button(named(offer.bid.word), offer.bid),
            offer.write && h('button', { class: 'main', disabled: !offer.written, onclick: () => act.play(offer.written) }, named(offer.write.word)),
            play?.type === 'play' && !others.length && !isCell(keyOf(play.to)) && button(playing(play), play),
            offer.rolling && button('Roll', offer.rolling, offer.score ? '' : 'main'),
            offer.score && button(`Score ${offer.score.points}`, offer.score),
            offer.onlyTurn && button(named(offer.onlyTurn.word) ?? (pileAt(offer.onlyTurn.to).layout === 'SPREAD' ? 'Draw a card' : 'Turn a card'), offer.onlyTurn),
        ].flat();
    }

    const said = view.notice && [place.players[view.notice.seat], plain(named(view.notice.text))].filter(Boolean).join(' ');

    function result() {
        return h('div', { class: 'over late' }, h('section', { class: 'sheet' },
            h('h1', {}, 'Game over'),
            said && h('h2', {}, said),
            h('ol', { class: 'places' }, showing.places.map((tied, index) =>
                h('li', { class: tied.includes(near.seat) ? 'you' : '' }, h('span', {}, PLACES[index] ?? `${index + 1}th`), h('span', {}, listed(tied.map((seat) => place.players[seat])))))),
            h('p', { class: 'status' }, returning ? 'Reconnecting…' : `Waiting for ${place.players[0]} to deal`),
            h('button', { onclick: act.leave }, 'Leave'),
        ));
    }

    // How a pile that is drawn as one thing is
    const whole = { PEG: (pile) => pegBoard(pile, touch(pile)[1]), PAPER: paper, LETTER_DIE: (pile) => letterTray(pile, offer.typed, showing.timer, act) };
    const [wholes, shared] = [true, false].map((isWhole) => pilesOf(undefined, ['seat', 'middle', 'owned']).filter(({ kind }) => kind in whole === isWhole));
    const across = ({ layout, pieces }) => (layout === 'STACK' ? 1 : layout === 'HEAP' ? HEAP : 1 + CLOSE * Math.max(pieces.length - 1, 0));
    // What everyone plays to has a line of its own, under what only lies there
    const [amid, beside] = [true, false].map((isMiddle) => shared.filter((pile) => (placeOf(pile) === 'middle') === isMiddle));
    const length = Math.max(...[amid, beside].map((piles) => piles.reduce((sum, pile) => sum + across(pile), 0)));
    const played = group(pilesOf(near.seat, ['middle']), 'middle');
    const scores = (ours) => (view.scores ?? []).filter(({ side }) => side.includes(near.seat) === ours).map((score) => scoreCards(score, ours ? 'Us' : 'Them'));
    const aside = view.piles.filter((pile) => pile.layout === 'ASIDE' && pile.pieces.length).map((pile) => `${pile.label}: ${pile.pieces.length}`);

    // What is drawn whole, or a hand laid down in the middle, takes the height of another row
    const isCrowded = wholes.length || (shared.length === 1 && placeOf(shared[0]) === 'owned');

    return h('div', { class: `table ${isCrowded ? 'crowded' : ''} ${view.board ? 'pictured' : ''}` },
        h('header', {}, h('strong', {}, place.game), h('span', {}, factsOf()), view.notebook && h('button', { onclick: act.note }, 'Notebook'), place.guide && h('button', { onclick: act.read }, 'How to play'), h('button', { onclick: act.leave }, 'Leave')),
        view.sheet ? scoreSheet(view.sheet) : lanes.length ? h('section', { class: 'lanes', style: `--lanes: ${lanes.length}` }, inLanes()) : h('section', { class: 'far', style: `--seats: ${far.length}` }, far.map((seat) =>
            h('div', { class: 'seat' }, seatName(seat), group(pilesOf(seat.seat, ['seat'])), group(pilesOf(seat.seat, ['middle']), 'middle')))),
        h('section', { class: 'shared', style: `--length: ${Math.max(length, 1)}` }, board(), wholes.map((pile) => whole[pile.kind](pile)), inMiddle(beside), group(amid, 'middle'), h('p', { class: `notice ${view.notice?.sound === 'CHEER' ? 'cheered' : ''}`, style: `--letters: ${said?.length}`, 'aria-live': 'polite' }, said), h('small', {}, aside.join(' · '))),
        h('section', { class: 'near' },
            view.scores?.length ? h('div', { class: 'scored' }, scores(true), played, scores(false)) : played,
            group(pilesOf(near.seat, ['seat'])),
            h('div', { class: 'controls' },
                seatName(near),
                isHidden !== undefined && h('button', { class: 'sort', onclick: act.peek }, isHidden ? 'Peek' : 'Hide'),
                hand?.pieces.length > 1 && lookOf(hand).isSorted && !PRINTS[view.deck] && h('button', { class: 'sort', onclick: act.sort }, `Sort by ${orderWords(hand)[order === 'suit' ? 'rank' : 'suit']}`),
                h('span', { class: 'hint', 'aria-live': 'polite' }, hint()),
                offer.bid && bidder(),
                view.hasKeyboard ? keyboard(offer, act) : wholes.some(({ kind }) => kind === 'LETTER_DIE') && typedLine(offer.typed),
                h('div', { class: 'buttons' }, buttons()),
            ),
            hand && h('div', { class: 'hand' }, spot(hand)),
        ),
        showing.places && result(),
        notes && view.notebook && h('div', { class: 'over' }, h('section', { class: 'sheet notebook' }, scoreSheet(view.notebook, notes), h('button', { class: 'main', onclick: act.note }, 'Close'))),
    );
}
