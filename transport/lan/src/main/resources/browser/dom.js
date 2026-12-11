const SVG = ['svg', 'g', 'use', 'circle', 'path'];

/** An element. Its children are elements or text, never markup: much of the text is what another player typed. */
export function h(tag, { onclick = null, onsubmit = null, ...attributes } = {}, ...children) {
    const space = SVG.includes(tag) ? 'http://www.w3.org/2000/svg' : 'http://www.w3.org/1999/xhtml';
    const node = Object.assign(document.createElementNS(space, tag), { onclick, onsubmit });

    for (const [name, value] of Object.entries(attributes)) {
        if (value !== undefined && value !== false) node.setAttribute(name, value);
    }
    node.append(...children.flat().filter(Boolean));

    return node;
}

/** Makes `old` the same as `fresh`, keeping what it can, so that nothing under the pointer is replaced halfway through a click. */
export function update(old, fresh) {
    if (old.nodeName !== fresh.nodeName) {
        old.replaceWith(fresh);
        return;
    }
    if (old.nodeType === Node.TEXT_NODE) {
        if (old.data !== fresh.data) old.data = fresh.data;
        return;
    }

    for (const { name } of [...old.attributes]) {
        if (!fresh.hasAttribute(name)) old.removeAttribute(name);
    }
    for (const { name, value } of fresh.attributes) {
        if (old.getAttribute(name) !== value) old.setAttribute(name, value);
    }
    old.onclick = fresh.onclick;
    old.onsubmit = fresh.onsubmit;

    const children = [...fresh.childNodes];
    // What is drawn over a piece as it turns, and chips on their way, go by themselves
    const were = [...old.childNodes].filter((node) => !node.matches?.('.was, .thrown'));
    were.splice(children.length).forEach((node) => node.remove());
    children.forEach((child, index) => {
        if (were[index]) update(were[index], child);
        else old.append(child);
    });
}
