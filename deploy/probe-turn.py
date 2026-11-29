# -*- coding: utf-8 -*-
"""External probe of the Subrosa call relay. Run it from a machine that is NOT
the relay host, so the path it exercises is the one a client takes: internet
-> firewall -> coturn. A check run on the host proves only that the daemon is
up. See docs/DEPLOY.md, "The call relay (STUN + TURN)".

Two checks:
  1. STUN Binding over UDP/4433  -- the endpoint that replaces Google's STUN.
  2. TURN Allocate over TCP/4433 -- what "hide my IP during calls" needs,
     with the long-term credential, so a 401-then-success proves the
     credential the app server hands out is the one coturn accepts.

Nothing secret is printed: the password arrives in an env var and the mapped
addresses are masked to their first two octets.
"""
import hashlib
import hmac
import os
import secrets
import socket
import struct
import sys

HOST = "turn.subrosamessenger.com"
PORT = 4433
COOKIE = 0x2112A442

BINDING_REQUEST = 0x0001
ALLOCATE_REQUEST = 0x0003
REFRESH_REQUEST = 0x0004

ATTR_MAPPED = 0x0001
ATTR_USERNAME = 0x0006
ATTR_MESSAGE_INTEGRITY = 0x0008
ATTR_ERROR_CODE = 0x0009
ATTR_LIFETIME = 0x000D
ATTR_REALM = 0x0014
ATTR_NONCE = 0x0015
ATTR_XOR_RELAYED = 0x0016
ATTR_REQUESTED_TRANSPORT = 0x0019
ATTR_XOR_MAPPED = 0x0020


def mask(addr):
    parts = addr.split(".")
    return ".".join(parts[:2] + ["x", "x"]) if len(parts) == 4 else "?"


def pad(b):
    return b + b"\x00" * ((4 - len(b) % 4) % 4)


def attr(kind, value):
    return struct.pack("!HH", kind, len(value)) + pad(value)


def message(kind, txid, body):
    return struct.pack("!HHI", kind, len(body), COOKIE) + txid + body


def parse(data):
    kind, length = struct.unpack("!HH", data[:4])
    out = {}
    i = 20
    end = 20 + length
    while i + 4 <= end:
        a, alen = struct.unpack("!HH", data[i:i + 4])
        out[a] = data[i + 4:i + 4 + alen]
        i += 4 + alen + ((4 - alen % 4) % 4)
    return kind, out


def xor_address(value):
    _, family, xport = struct.unpack("!BBH", value[:4])
    port = xport ^ (COOKIE >> 16)
    if family != 0x01:
        return "ipv6", port
    raw = struct.unpack("!I", value[4:8])[0] ^ COOKIE
    return socket.inet_ntoa(struct.pack("!I", raw)), port


def long_term_key(user, realm, password):
    return hashlib.md5(("%s:%s:%s" % (user, realm, password)).encode()).digest()


def with_integrity(kind, txid, body, key):
    # The length in the header must already count the MESSAGE-INTEGRITY
    # attribute (24 bytes) while the HMAC is computed over everything before
    # it. Getting this wrong is the usual reason a hand-rolled STUN client
    # gets 401 forever.
    header = struct.pack("!HHI", kind, len(body) + 24, COOKIE) + txid
    digest = hmac.new(key, header + body, hashlib.sha1).digest()
    return header + body + attr(ATTR_MESSAGE_INTEGRITY, digest)


def read_stun_tcp(sock):
    head = b""
    while len(head) < 20:
        chunk = sock.recv(20 - len(head))
        if not chunk:
            raise RuntimeError("relay closed the connection")
        head += chunk
    length = struct.unpack("!H", head[2:4])[0]
    body = b""
    while len(body) < length:
        chunk = sock.recv(length - len(body))
        if not chunk:
            raise RuntimeError("relay closed mid-message")
        body += chunk
    return head + body


def check_stun_udp():
    txid = secrets.token_bytes(12)
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.settimeout(6)
    try:
        sock.sendto(message(BINDING_REQUEST, txid, b""), (HOST, PORT))
        data, _ = sock.recvfrom(2048)
    finally:
        sock.close()
    kind, attrs = parse(data)
    if kind != 0x0101:
        return False, "unexpected response type 0x%04x" % kind
    value = attrs.get(ATTR_XOR_MAPPED) or attrs.get(ATTR_MAPPED)
    if not value:
        return False, "no mapped address in the response"
    ip, port = xor_address(value)
    return True, "STUN/UDP ok, it sees us as %s:%d" % (mask(ip), port)


def check_turn_tcp(user, password):
    body = attr(ATTR_REQUESTED_TRANSPORT, b"\x11\x00\x00\x00")
    sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    sock.settimeout(8)
    try:
        sock.connect((HOST, PORT))
        txid = secrets.token_bytes(12)
        sock.sendall(message(ALLOCATE_REQUEST, txid, body))
        kind, attrs = parse(read_stun_tcp(sock))
        if kind != 0x0113:
            return False, "expected a 401 challenge, got 0x%04x" % kind
        code = attrs.get(ATTR_ERROR_CODE, b"\x00\x00\x04\x01")
        if code[2] * 100 + code[3] != 401:
            return False, "challenge was %d, not 401" % (code[2] * 100 + code[3])
        realm = attrs[ATTR_REALM]
        nonce = attrs[ATTR_NONCE]

        key = long_term_key(user, realm.decode(), password)
        txid = secrets.token_bytes(12)
        body2 = (attr(ATTR_REQUESTED_TRANSPORT, b"\x11\x00\x00\x00")
                 + attr(ATTR_USERNAME, user.encode())
                 + attr(ATTR_REALM, realm)
                 + attr(ATTR_NONCE, nonce))
        sock.sendall(with_integrity(ALLOCATE_REQUEST, txid, body2, key))
        kind, attrs = parse(read_stun_tcp(sock))
        if kind == 0x0113:
            code = attrs.get(ATTR_ERROR_CODE, b"\x00\x00\x00\x00")
            return False, ("credential rejected: %d %s"
                           % (code[2] * 100 + code[3], attrs.get(ATTR_ERROR_CODE, b"")[4:].decode("utf-8", "replace")))
        if kind != 0x0103:
            return False, "unexpected allocate response 0x%04x" % kind
        relayed = attrs.get(ATTR_XOR_RELAYED)
        if not relayed:
            return False, "allocation succeeded but carried no relayed address"
        rip, rport = xor_address(relayed)
        lifetime = struct.unpack("!I", attrs[ATTR_LIFETIME])[0] if ATTR_LIFETIME in attrs else -1

        # Hand the allocation back rather than letting it idle out, so a
        # repeated run does not eat into user-quota.
        txid = secrets.token_bytes(12)
        release = (attr(ATTR_LIFETIME, b"\x00\x00\x00\x00")
                   + attr(ATTR_USERNAME, user.encode())
                   + attr(ATTR_REALM, realm)
                   + attr(ATTR_NONCE, nonce))
        sock.sendall(with_integrity(REFRESH_REQUEST, txid, release, key))
        return True, ("TURN/TCP ok, relay port %d (range 49200-49400: %s), "
                      "lifetime %ds, realm %s"
                      % (rport, "yes" if 49200 <= rport <= 49400 else "NO",
                         lifetime, realm.decode()))
    finally:
        sock.close()


def main():
    user = os.environ.get("SUBROSA_TURN_USER", "")
    password = os.environ.get("SUBROSA_TURN_PASS", "")
    ok_all = True

    ok, msg = check_stun_udp()
    print(("PASS  " if ok else "FAIL  ") + msg)
    ok_all = ok_all and ok

    if not user or not password:
        print("SKIP  TURN allocate: no credential in the environment")
        return 1
    try:
        ok, msg = check_turn_tcp(user, password)
    except Exception as exc:
        ok, msg = False, "TURN/TCP failed: %s: %s" % (type(exc).__name__, exc)
    print(("PASS  " if ok else "FAIL  ") + msg)
    return 0 if (ok_all and ok) else 1


if __name__ == "__main__":
    sys.exit(main())
