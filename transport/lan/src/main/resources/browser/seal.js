const { bitArray, cipher, codec, hash, misc, mode } = sjcl;

/** The invite this page was opened with, where the table is not nearby. */
export const invite = location.hash.match(/gamenight:([\w-]+)/)?.[1];

/** As `Seal` in Seal.kt. Browsers have a cipher of their own only for pages sent over https, which a phone cannot send. */
class Seal {
    #cipher;
    #number = 0;

    constructor(secret, sender, hellos) {
        this.#cipher = new cipher.aes(new misc.hmac(secret, hash.sha256).encrypt(bitArray.concat(codec.utf8String.toBits(sender), hellos)));
    }

    seal(message) {
        const number = [0, ++this.#number];

        return codec.base64.fromBits([...number, ...mode.gcm.encrypt(this.#cipher, codec.utf8String.toBits(message), [0, ...number], [], 128)]);
    }

    /** Throws if this was not sealed by the other end, or was heard before. */
    open(sealed) {
        const [high, low, ...rest] = codec.base64.toBits(sealed);
        if (high !== 0 || !(low > this.#number)) throw new Error('Heard before');

        const message = codec.utf8String.fromBits(mode.gcm.decrypt(this.#cipher, rest, [0, high, low], [], 128));
        this.#number = low;

        return message;
    }
}

/** A WebSocket sealed as `sealed` in Seal.kt has it, which is open once the host has shown that it knows the invite's secret. */
export class SealedSocket {
    #socket;
    #mine;
    #theirs;
    #isOpen = false;

    constructor(address) {
        const hello = [...crypto.getRandomValues(new Int32Array(8))];

        this.#socket = new WebSocket(address);
        this.#socket.onopen = () => this.#socket.send(codec.base64.fromBits(hello));
        this.#socket.onmessage = ({ data }) => {
            if (this.#theirs) this.#hear(data);
            else this.#greet([...codec.base64.toBits(data), ...hello]);
        };
        this.#socket.onclose = (event) => this.onclose(event);
    }

    get readyState() {
        return this.#isOpen ? this.#socket.readyState : WebSocket.CONNECTING;
    }

    send(message) {
        this.#socket.send(this.#mine.seal(message));
    }

    close() {
        this.#socket.close();
    }

    #greet(hellos) {
        // After the invite's version, address and port
        const secret = bitArray.bitSlice(codec.base64url.toBits(invite), 56, 184);

        this.#mine = new Seal(secret, 'GUEST', hellos);
        this.#theirs = new Seal(secret, 'HOST', hellos);
        this.send('');
    }

    #hear(sealed) {
        let data;

        try {
            data = this.#theirs.open(sealed);
        } catch {
            this.close();
            this.onclose({ isOldInvite: !this.#isOpen });
            return;
        }

        if (this.#isOpen) {
            this.onmessage({ data });
        } else {
            this.#isOpen = true;
            this.onopen();
        }
    }
}
