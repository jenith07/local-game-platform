// How far the pointer goes, in pixels, before it is no longer a click
const SLOP = 6;

// How long a piece stays where it was dropped for the host to say that it may lie there
const DROPPED = 1000;

// How large a space of a printed board is to a click or a drop, in pixels, if it is smaller than that
const TOUCHABLE = 48;

/** The piece of a cell that moves: its top one, unless it is spread out. */
const moverOf = (cell) => cell.querySelector('.slot > .card:is(.can, .picked)') ?? cell.querySelector('.slot:last-child > .card');

function lay(cell, x, y) {
    const piece = moverOf(cell);

    for (const each of cell.querySelectorAll('.slot > .card')) each.style.translate = each === piece && (x || y) ? `${x}px ${y}px` : '';
    cell.style.zIndex = x || y ? 2 : '';
}

/** The nearest space of a printed `board` that a piece can go to, if it is near enough. */
function nearTo(board, x, y) {
    const far = (cell) => {
        const { left, right, top, bottom } = cell.getBoundingClientRect();
        return Math.hypot(Math.max(left - x, x - right, 0), Math.max(top - y, y - bottom, 0));
    };
    const isNear = (cell) => far(cell) < (TOUCHABLE - Math.min(cell.offsetWidth, cell.offsetHeight)) / 2;

    return [...board?.querySelectorAll('button.whole') ?? []].filter(isNear).sort((a, b) => far(a) - far(b))[0];
}

addEventListener('click', ({ target, clientX, clientY, isTrusted }) => {
    if (isTrusted && !target.closest?.('button')) nearTo(target.closest?.('.board.printed'), clientX, clientY)?.click();
});

/** The cell to drop on at a point of the window, where others may stand in front of it. What is dragged there is over it, and not to be found. */
function cellAt(x, y) {
    const cells = document.elementsFromPoint(x, y).map((node) => node.closest('.cell')).filter(Boolean);

    return cells.find((cell) => cell.matches('button.whole')) ?? nearTo(document.querySelector('.board.printed'), x, y) ?? cells[0];
}

/** Tells `drag` of each move of the pointer that went `down`, and `drop` of its end. */
export function follow(down, drag, drop) {
    const over = new AbortController();
    const hear = (type, heard) => addEventListener(type, (event) => event.pointerId === down.pointerId && heard(event), { signal: over.signal });

    hear('pointermove', drag);
    for (const type of ['pointerup', 'pointercancel']) {
        hear(type, (event) => {
            over.abort();
            drop(event);
        });
    }
}

/**
 * Lets a piece on a board be dragged as well as clicked. It is the same two clicks: one on its cell as it is dragged off, if it is not
 * picked yet, and one on the cell it is dropped on.
 */
addEventListener('pointerdown', (down) => {
    const cell = down.target.closest?.('button.cell');
    if (!cell || down.button || !moverOf(cell)?.matches('.can, .picked')) return;

    let isDragged = false;
    let hasPicked = false;

    function drag(move) {
        const [x, y] = [move.clientX - down.clientX, move.clientY - down.clientY];
        if (!isDragged && Math.hypot(x, y) < SLOP) return;

        if (!isDragged && !moverOf(cell)?.matches('.picked')) {
            cell.click();
            hasPicked = true;
        }
        isDragged = true;
        // Again each time, since the page may have been drawn anew
        cell.classList.add('dragged');
        lay(cell, x, y);
    }

    function drop(up) {
        if (!isDragged) return;

        // The browser's own click, where it is dropped, is not one of the two
        const swallow = (click) => click.isTrusted && click.stopPropagation();
        addEventListener('click', swallow, true);
        setTimeout(() => removeEventListener('click', swallow, true));

        // A slip over a tower is no drag to what is behind it
        const { left, right, top, bottom, width } = cell.getBoundingClientRect();
        const isSlip = up.clientX > left && up.clientX < right && up.clientY > top && up.clientY < bottom && Math.hypot(up.clientX - down.clientX, up.clientY - down.clientY) < width / 2;
        const to = up.type === 'pointerup' && (isSlip ? cell : cellAt(up.clientX, up.clientY));
        const goes = to?.matches?.('button.whole');

        cell.classList.remove('dragged');
        setTimeout(() => lay(cell, 0, 0), goes ? DROPPED : 0);
        if (goes) to.click();
        // Dropped where it was, it was only touched
        else if (hasPicked && to !== cell) cell.click();
    }

    follow(down, drag, drop);
});
