// What a seat can do, worked out as the app's `Offer` does: a change to one is a change to both

export const keyOf = ({ name, seat }) => (seat === undefined ? name : `${name}:${seat}`);

/** Whether the table shows what a pile is called. */
export const isNamed = ({ layout, label, place }) => ['STACK', 'HEAP', 'LOOSE'].includes(layout) && label !== '' && place?.type !== 'cell';

/** Whether the card at `position` of the pile with the key `pile` is one of the two a swap is of. */
const isEnd = (swap, pile, position) => (keyOf(swap.from) === pile && swap.position === position) || (keyOf(swap.with) === pile && swap.other === position);
const isPickOf = (swap, { from, positions }) => positions.length === 1 && isEnd(swap, from, positions[0]);

const holds = (play, pick) => keyOf(play.from) === pick.from && pick.positions.every((position) => play.positions.includes(position)) && pick.positions.length <= (play.most ?? play.positions.length);

/** What a bid is on, in words that sort from low to high. */
export const bidOn = ({ face, suit }) => `${face ?? suit ?? 'no trump'}`;

const isSame = (one, other) => JSON.stringify(one) === JSON.stringify(other);

/** Whether a seat offered `offered` may make `move`, as the app's `Move.covers` has it. */
export const covers = (offered, move) => ({ roll: coversRoll, write: coversWritten }[offered.type] ?? coversOther)(offered, move);

const coversRoll = (offered, move) => move.type === 'roll' && keyOf(offered.pile) === keyOf(move.pile) && (move.kept ?? []).every((position) => offered.kept?.includes(position));
const isOf = (offered, write) => isSame({ ...offered, text: '' }, { ...write, text: '' });
const coversWritten = (offered, move) => isOf(offered, move) && move.text.length >= offered.least && move.text.length <= offered.most && (offered.spaced ? /^[A-Z]+( [A-Z]+)*$/ : /^[A-Z]+$/).test(move.text);
const coversOther = (offered, move) => JSON.stringify(offered.most ? { ...offered, positions: move.positions } : offered) === JSON.stringify(move)
    && (!offered.most || move.positions.every((position) => offered.positions.includes(position)));

/**
 * What this seat can do, worked out from its legal moves alone. It is the app's `Offer` (Picking.kt), which says why each
 * thing is as it is, over again: a change to either is a change to both. A pick is cards at `positions` of the pile with
 * the key `from`, which then held all of `among`, or with no positions the whole of a pile that `lifts`.
 * `chosen` is the bid or the score last chosen, or what has been typed, if any.
 */
export class Offer {
    #cards;
    #plays;
    #swaps;
    #roll;

    constructor(view, moves, picked, chosen) {
        const kind = (type) => moves.filter((move) => move.type === type);
        const from = ({ from: pile }) => keyOf(pile);
        // One per pile
        const flips = [...new Map(kind('flip').map((flip) => [from(flip), flip])).values()];
        const onlyTurns = moves.every(({ type }) => type === 'flip');
        const takes = kind('take');

        this.#cards = new Map(view.piles.map((pile) => [keyOf(pile.id), JSON.stringify(pile.pieces)]));
        this.#plays = kind('play');
        this.#swaps = kind('swap');
        this.keys = new Map(kind('say').filter(({ word }) => view.hasKeyboard && /^[A-Z]$/.test(word)).map((say) => [say.word, say]));
        this.says = kind('say').filter((say) => !say.bid && !this.keys.has(say.word));
        [this.write] = kind('write');
        const typed = this.write && isOf(this.write, chosen) ? chosen : this.write;
        this.typed = typed && { ...typed, text: typed.text ?? '' };
        const written = typed && { ...this.typed, text: this.typed.text.trimEnd() };
        this.written = written && covers(this.write, written) ? written : undefined;
        this.bids = kind('say').filter((say) => say.bid);
        this.bid = this.bids.find((say) => isSame(say, chosen)) ?? this.bids[0];
        this.scores = new Map(kind('score').map((score) => [score.line, score]));
        this.score = kind('score').find((score) => isSame(score, chosen));
        this.points = new Map(kind('point').map((point) => [point.seat, point]));
        [this.#roll] = kind('roll');
        this.keeps = this.#roll?.kept?.length > 0;
        this.sources = new Set([...this.#plays.map(from), ...this.#swaps.flatMap((swap) => [keyOf(swap.from), keyOf(swap.with)]), ...(this.keeps ? [keyOf(this.#roll.pile)] : [])]);
        this.lifts = new Set(takes.map(from).filter((pile, at, all) => all.indexOf(pile) !== at && !this.sources.has(pile)));

        const whole = takes.filter((take) => !this.lifts.has(from(take)));
        const named = new Map(view.piles.filter(isNamed).map(({ id, label }) => [keyOf(id), label]));
        const pressed = new Set([...named.keys(), ...this.sources, ...flips.map(from)]);
        this.pressed = whole.filter((take) => pressed.has(from(take)));
        this.touchesPiles = this.lifts.size > 0 || this.pressed.length < whole.length;

        this.pick = this.#kept(picked) ?? (picked && this.#cards.get(picked.from) === picked.among && (this.lifts.has(picked.from) || this.#plays.some((play) => holds(play, picked)) || this.#swaps.some((swap) => isPickOf(swap, picked))) ? picked : this.#inHand(view, moves));
        this.rolling = this.#rolling(view);
        this.onlyTurn = flips.length === 1 && onlyTurns ? flips[0] : null;
        this.turns = flips.length > 1 && onlyTurns ? flips.map((flip) => named.get(from(flip))) : [];

        const ready = this.pick ? [
            ...this.#plays.filter((play) => holds(play, this.pick) && (play.most || play.positions.length === this.pick.positions.length))
                .map((play) => ({ ...play, positions: [...this.pick.positions].sort((a, b) => a - b) })),
            ...takes.filter((take) => from(take) === this.pick.from && this.lifts.has(this.pick.from)),
        ] : [];
        this.ready = new Map(ready.map((move) => [keyOf(move.to), move]));

        const cells = new Set(view.piles.filter(({ place }) => place?.type === 'cell').map(({ id }) => keyOf(id)));
        const taken = whole.filter((take) => (!this.pick || cells.has(from(take))) && !(this.pressed.includes(take) && this.#plays.some(({ to }) => keyOf(to) === from(take))));
        const said = this.says.flatMap((say) => (say.at ?? []).map((pile) => [keyOf(pile), say]));
        const pointed = view.piles.filter(({ id }) => this.points.has(id.seat)).map(({ id }) => [keyOf(id), this.points.get(id.seat)]);
        const touches = [...[...flips, ...taken].map((move) => [from(move), move]), ...said, ...pointed];
        const once = touches.filter(([pile]) => !this.sources.has(pile) && touches.filter(([other]) => other === pile).length === 1);
        this.touches = new Map([...once, ...this.ready]);
    }

    /** A bid of each face or suit there is to bid on, from low to high. */
    get bidKinds() {
        const kinds = new Map(this.bids.map(({ bid }) => [bidOn(bid), bid]));

        return [...kinds.keys()].sort().map((on) => kinds.get(on));
    }

    /** Of the bids like `kind`, the one whose count is nearest to `count`. */
    nearest(count, kind) {
        const off = (say) => Math.abs(say.bid.count - count);

        return this.bids.filter((say) => bidOn(say.bid) === bidOn(kind)).sort((a, b) => off(a) - off(b))[0];
    }

    isPicked(pile, position) {
        return this.pick?.from === pile && this.pick.positions.includes(position);
    }

    canPlay(pile, position) {
        return this.#canKeep(pile, position) || this.#playsOf(pile, position).length > 0 || this.#swapsOf(pile, position).length > 0;
    }

    canTouch(pile, position) {
        return Boolean(this.swap(pile, position)) || this.touch(pile, position) !== this.pick;
    }

    swap(pile, position) {
        const { pick } = this;

        return pick && !this.isPicked(pile, position) ? this.#swapsOf(pile, position).find((swap) => isPickOf(swap, pick)) : undefined;
    }

    touch(pile, position) {
        const { pick } = this;
        const plays = this.#playsOf(pile, position);

        if (this.isPicked(pile, position)) {
            const left = pick.positions.filter((other) => other !== position);
            return left.length ? { ...pick, positions: left } : null;
        }
        if (!this.canPlay(pile, position)) return pick;
        if (this.#canKeep(pile, position)) return { from: pile, positions: [...(pick?.from === pile ? pick.positions : []), position], among: this.#cards.get(pile) };
        if (plays.some((play) => play.positions.some((other) => this.isPicked(pile, other)))) {
            const wider = { ...pick, positions: [...pick.positions, position] };
            return this.#plays.some((play) => holds(play, wider)) ? wider : pick;
        }
        return { from: pile, positions: [position], among: this.#cards.get(pile) };
    }

    /** What is typed once a key has been: a letter, a space, or Backspace for the last of them to go. */
    type(key) {
        const { text, most, spaced } = this.typed;
        const fits = text.length < most && (key !== ' ' || (spaced && /[A-Z]$/.test(text)));

        return { ...this.typed, text: key === 'Backspace' ? text.slice(0, -1) : fits ? text + key : text };
    }

    lift(pile) {
        return this.pick?.from === pile ? null : { from: pile, positions: [], among: this.#cards.get(pile) };
    }

    #inHand(view, moves) {
        const plays = this.#plays;
        const [first] = plays;
        if (!first || !plays.every(({ from, positions }) => isSame([from, positions], [first.from, first.positions]))) return null;

        const cells = new Set(view.piles.filter(({ place }) => place?.type === 'cell').map(({ id }) => keyOf(id)));
        const isOnBoard = first.positions.length === 1 && !this.#swaps.length && plays.every(({ to }) => cells.has(keyOf(to)));
        const isForegone = first.from.seat === undefined && plays.length > 1 && plays.length === moves.length && plays.every(({ most }) => !most);

        return isOnBoard || isForegone ? { from: keyOf(first.from), positions: first.positions, among: this.#cards.get(keyOf(first.from)) } : null;
    }

    #canKeep(pile, position) {
        return this.keeps && keyOf(this.#roll.pile) === pile && this.#roll.kept.includes(position);
    }

    #kept(picked) {
        if (!this.keeps || picked?.from !== keyOf(this.#roll.pile)) return null;

        const now = this.#cards.get(picked.from);
        const [were, are] = [picked.among, now].map((cards) => JSON.parse(cards));
        const positions = picked.positions.filter((position) => this.#canKeep(picked.from, position) && isSame(were[position], are[position]));

        return positions.length ? { ...picked, positions, among: now } : null;
    }

    #rolling(view) {
        if (!this.#roll) return null;

        const pile = keyOf(this.#roll.pile);
        const kept = this.pick?.from === pile ? [...this.pick.positions].sort((a, b) => a - b) : [];

        return kept.length < view.piles.find(({ id }) => keyOf(id) === pile).pieces.length ? { ...this.#roll, kept } : null;
    }

    #swapsOf(pile, position) {
        return this.#swaps.filter((swap) => isEnd(swap, pile, position));
    }

    #playsOf(pile, position) {
        return this.#plays.filter((play) => keyOf(play.from) === pile && play.positions.includes(position));
    }
}
