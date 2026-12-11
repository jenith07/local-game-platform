import { h, update } from './dom.js';
import { flying } from './fly.js';
import { toApp } from './launch.js';
import { LOOKS, drawPiece } from './pieces.js';
import { invite } from './seal.js';
import { table } from './table.js';

// The longest name a table shows
const LONGEST_NAME = 24;

/** Shows `state` on the page: how this browser stands with the table, with what it is offered there. */
export function draw(page, state, offer, { reading, order, medium }, act) {
    const fresh = h('main', { id: page.id }, screen(state, offer, order, medium, act), reading && state.place && guideOver(state.place, act));

    flying(page, () => update(page, fresh));
}

function screen(state, offer, order, medium, act) {
    if (state.parted) return parted(state, act);
    if (state.showing) return table(state, offer, order, act);
    if (state.place?.ballot) return vote(state, medium, act);
    if (state.place) return lobby(state, act);
    if (state.joining) return h('section', { class: 'sheet' }, h('h1', {}, 'Joining…'));
    return welcome(act);
}

function welcome(act) {
    const join = (event) => {
        const name = event.target.elements.name.value.trim();

        event.preventDefault();
        if (name) act.join(name);
    };

    return h('form', { class: 'sheet', onsubmit: join },
        h('h1', {}, 'Game Night'),
        toApp && h('a', { href: toApp }, 'Open in the Game Night app'),
        h('label', { for: 'name' }, 'What should friends call you?'),
        h('input', { id: 'name', name: 'name', maxlength: LONGEST_NAME, value: localStorage.getItem('name') ?? '', required: '', autofocus: '', autocomplete: 'off' }),
        h('button', { class: 'main' }, 'Join the table'),
    );
}

function lobby({ place, returning }, act) {
    const [host] = place.players;

    return h('section', { class: 'sheet' },
        h('h1', {}, place.game),
        h('h2', {}, `${host}'s table`),
        h('ol', { class: 'players' }, place.players.map((name, seat) => h('li', {}, h('span', {}, name), seat === place.seat && h('small', {}, 'You')))),
        h('p', { class: 'status' }, returning ? 'Reconnecting…' : `Waiting for ${host} to deal`),
        h('button', { onclick: act.leave }, 'Leave'),
        standings(place),
        guide(place),
    );
}

/** A vote on the next game, with a tab for each medium there are games of: `medium` is open, if there are any of it. */
function vote({ place, returning }, medium, act) {
    const { ballot, players, seat } = place;
    const voted = new Set(ballot.flatMap(({ votes = [] }) => votes)).size;
    const gamesOf = (kind) => ballot.filter(({ medium = 'CARD' }) => medium === kind);
    const tabs = Object.keys(LOOKS).filter((kind) => gamesOf(kind).length > 0);
    const open = tabs.includes(medium) ? medium : tabs[0];

    return h('section', { class: 'sheet' },
        h('h1', {}, 'Vote on next game'),
        h('p', { class: 'status' }, "Check every game you'd play."),
        tabs.length > 1 && h('div', { class: 'tabs', role: 'tablist' }, tabs.map((kind) => h('button', { role: 'tab', 'aria-selected': `${kind === open}`, onclick: () => act.list(kind) }, LOOKS[kind].called))),
        h('div', { class: 'ballot' }, gamesOf(open).map(({ game, votes = [] }) => {
            const isFor = votes.includes(seat);

            return h('button', { role: 'checkbox', 'aria-checked': isFor ? 'true' : 'false', onclick: () => act.vote(game, !isFor) },
                h('svg', {}, h('use', { href: `#${game.replace(/[^a-z]/gi, '')}` })),
                h('span', {}, game),
                h('small', {}, votes.map((voter) => players[voter]).join(', ')),
                h('strong', {}, votes.length > 0 && `${votes.length}`),
            );
        })),
        h('p', { class: 'status' }, returning ? 'Reconnecting…' : `${voted} of ${players.length} have voted. Waiting for ${players[0]} to end the vote`),
        h('button', { onclick: act.leave }, 'Leave'),
    );
}

function standings({ standings: tonight = [] }) {
    const row = (cell, ...columns) => h('tr', {}, columns.map((words) => h(cell, {}, `${words}`)));

    return tonight.length > 0 && h('table', { class: 'standings' },
        row('th', 'Tonight', 'Played', 'Won', 'Lost'),
        tonight.map(({ player, tally: { played, won = 0, lost = 0 } }) => row('td', player, played, won, lost)),
    );
}

function guide({ guide: { howToPlay = [], rules = [], worths = [] } = {} }) {
    const choice = (rule) => rule.choice ?? (rule.on ? 'On' : 'Off');
    const drawn = ({ kind, pieces }) => h('span', { class: 'pieces' }, pieces.map((_, position) => drawPiece({ id: { name: 'worth' }, kind, pieces }, position)));

    return h('div', { class: 'guide' },
        worths.length > 0 && h('div', { class: 'worths' }, worths.flatMap((worth) => [drawn(worth), h('span', {}, worth.name), h('span', {}, worth.worth)])),
        howToPlay.length > 0 && h('h3', {}, 'How to play'),
        howToPlay.map((paragraph) => h('p', {}, paragraph)),
        rules.length > 0 && h('h3', {}, 'House rules at this table'),
        rules.map((rule) => h('p', { class: 'rule' }, h('span', {}, rule.label), h('span', {}, choice(rule)))),
    );
}

function guideOver(place, act) {
    return h('div', { class: 'over', onclick: act.read }, h('section', { class: 'sheet' }, h('h1', {}, place.game), guide(place), h('button', { class: 'main' }, 'Close')));
}

function parted({ place, parted: why }, act) {
    const host = place?.players[0] ?? 'The host';
    const network = invite ? 'Check that you are online. If the table has closed, ask for a new invite.' : "Check that this computer is still on the same Wi-Fi as the host's phone, or on its hotspot.";
    const [said, advice, again] = {
        FULL: ['The table is full.', '', 'Try again'],
        UNDER_WAY: ['A game is under way.', 'You can join once the host is back in the lobby.', 'Try again'],
        OTHER_VERSION: ["The host's phone has another version of Game Night.", 'Load this page again to get it.', 'Load again'],
        ENDED: [`${host} closed the table.`, '', 'Try again'],
        LOST: ['Lost the connection to the table.', network, 'Rejoin'],
        UNREACHABLE: ['Could not reach the table.', network, 'Try again'],
        OLD_INVITE: ['This invite is an old one.', 'It was to a table that has closed. Ask the host for a new invite.', 'Try again'],
        ELSEWHERE: ['You are at this table in another window.', '', 'Play here'],
    }[why];

    return h('section', { class: 'sheet' },
        h('h1', {}, said),
        advice && h('p', {}, advice),
        h('button', { class: 'main', onclick: why === 'OTHER_VERSION' ? () => location.reload() : act.rejoin }, again),
        h('button', { onclick: act.leave }, 'Leave'),
    );
}
