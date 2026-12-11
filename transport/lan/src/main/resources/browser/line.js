import { SealedSocket, invite } from './seal.js';
import { versions } from './versions.js';

// How long the host may take to answer. Over the internet that is longer: mobile data is at times silent for seconds
const ANSWERED_WITHIN = invite ? 10_000 : 6_000;

// How often a lost seat is asked for, and how long before it is given up
const ASK_EVERY = 2_000;
const PATIENCE = 30_000;

// How often the host is asked whether it is still there
const CHECK_EVERY = 3_000;

// The host closes a line in good order without a word only when its seat is taken up on another
const SEAT_TAKEN = 1000;

/**
 * The line to the host. Its `state` is how this browser stands with the table: `place` and `showing` are what the host
 * last said of the table and of the game dealt there, `parted` why it is no longer at the table, and `returning` since
 * when it has been asking for its seat back.
 */
export class Line {
    state = {};
    #onChange;
    #name;
    #socket;
    #nextCall;
    // When each version of the game being played was shown on this socket, oldest first
    #shown = [];

    constructor(onChange) {
        this.#onChange = onChange;
        setInterval(() => this.#check(), CHECK_EVERY);
    }

    join(name) {
        this.#name = name;
        this.#become({ joining: true });
        this.#call();
    }

    play(move) {
        const { match, version, moves, offeredSince, promptedSince } = this.state.showing;
        const shown = promptedSince && this.#shownAt(promptedSince[moves.indexOf(move)] ?? offeredSince);

        this.#send({ type: 'play', match, seen: version, move, after: shown && Math.round(performance.now() - shown) });
    }

    vote(game, isFor) {
        this.#send({ type: 'vote', game, isFor });
    }

    leave() {
        this.#hangUp();
        this.#become({});
    }

    #call() {
        const address = `ws://${location.host}/table`;
        const socket = invite ? new SealedSocket(address) : new WebSocket(address);
        const unanswered = setTimeout(() => this.#down(socket), ANSWERED_WITHIN);
        let isAnswered = false;
        this.#socket = socket;
        this.#shown = [];

        // The key outlives this window, so that one closed by mistake does not cost its player the seat
        socket.onopen = () => this.#send({ type: 'join', ...versions, name: this.#name, key: localStorage.getItem('key') });
        socket.onmessage = ({ data }) => {
            // Throws at the greeting of a table elsewhere, if this page is there without an invite
            const message = JSON.parse(data);

            clearTimeout(unanswered);
            isAnswered = true;
            if (socket === this.#socket) this.#heard(message);
        };
        socket.onclose = ({ code }) => this.#down(socket, isAnswered && code === SEAT_TAKEN);
    }

    #heard(message) {
        const { place, showing } = this.state;

        if (message.type === 'seated') {
            const sameGame = place?.key === message.key && showing?.match === message.match;

            localStorage.setItem('key', message.key);
            this.#become({ place: message, showing: sameGame ? showing : undefined });
        } else if (message.type === 'showing') {
            if (showing?.match !== message.match) this.#shown = [];
            this.#shown.push({ version: message.version, at: performance.now() });
            if (message.timer) message.timer.end = performance.now() + message.timer.left;
            this.#become({ place, showing: message });
        } else if (message.type === 'call') {
            this.#answer(message);
        } else if (message.type === 'parted') {
            this.#part(message.why);
        }
    }

    /** Says when this end is past a moment of a race, so that every move made here up to then has been sent. */
    #answer({ match, call, upTo }) {
        const shown = match === this.state.showing?.match ? this.#shownAt(upTo.since) : undefined;
        const wait = shown === undefined ? 0 : shown + upTo.after - performance.now();
        const answer = () => this.#send({ type: 'heard', call });

        // A window out of sight is kept waiting far longer than it asks to be
        if (wait > 0) setTimeout(answer, wait);
        else answer();
    }

    /**
     * A version never shown here, since another soon followed it, was as good as shown with the next. Undefined for one that
     * came up while this browser was away, which nobody can say how late it was shown.
     */
    #shownAt(since) {
        const first = this.#shown[0]?.version;
        if (first === undefined || (first > 0 && since <= first)) return undefined;

        return this.#shown.find(({ version }) => version >= since)?.at ?? performance.now();
    }

    #down(socket, isSeatTaken = false) {
        if (socket !== this.#socket) return;

        const { place, returning = Date.now() } = this.state;

        if (isSeatTaken) {
            this.#part('ELSEWHERE');
        } else if (!place) {
            this.#part('UNREACHABLE');
        } else if (Date.now() - returning > PATIENCE) {
            this.#part('LOST');
        } else {
            this.#hangUp();
            this.#nextCall = setTimeout(() => this.#call(), ASK_EVERY);
            this.#become({ ...this.state, returning });
        }
    }

    /** A page cannot ping over its socket, and a phone that has gone out of range says nothing, so it is asked for a file. */
    #check() {
        const socket = this.#socket;

        if (socket?.readyState === WebSocket.OPEN) {
            fetch('versions.js', { signal: AbortSignal.timeout(ANSWERED_WITHIN) }).catch(() => this.#down(socket));
        }
    }

    #part(why) {
        this.#hangUp();
        this.#become({ place: this.state.place, parted: why });
    }

    #hangUp() {
        const socket = this.#socket;

        clearTimeout(this.#nextCall);
        this.#socket = null;
        socket?.close();
    }

    #send(message) {
        if (this.#socket?.readyState === WebSocket.OPEN) this.#socket.send(JSON.stringify(message));
    }

    #become(state) {
        this.state = state;
        this.#onChange();
    }
}
