import * as cheerio from 'cheerio';
import * as htmlparser2 from 'htmlparser2';
import dayjs from 'dayjs';
import customParseFormat from 'dayjs/plugin/customParseFormat.js';
import utc from 'dayjs/plugin/utc.js';
import relativeTime from 'dayjs/plugin/relativeTime.js';
import { cbc, ecb } from '@noble/ciphers/aes';

dayjs.extend(customParseFormat);
dayjs.extend(utc);
dayjs.extend(relativeTime);

function toBytes(str) {
  if (typeof TextEncoder !== 'undefined') return new TextEncoder().encode(String(str));
  const out = [];
  const s = String(str);
  for (let i = 0; i < s.length; i++) {
    let c = s.charCodeAt(i);
    if (c < 0x80) out.push(c);
    else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
    else out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
  }
  return new Uint8Array(out);
}

function fromBytes(bytes) {
  if (typeof TextDecoder !== 'undefined') return new TextDecoder('utf-8').decode(bytes);
  let out = '';
  for (let i = 0; i < bytes.length; i++) out += String.fromCharCode(bytes[i]);
  return out;
}

function hexToBytes(hex) {
  const clean = String(hex || '').replace(/\s+/g, '');
  const out = new Uint8Array(clean.length >> 1);
  for (let i = 0; i < out.length; i++) out[i] = parseInt(clean.substr(i * 2, 2), 16);
  return out;
}

function bytesToHex(bytes) {
  let out = '';
  for (let i = 0; i < bytes.length; i++) out += bytes[i].toString(16).padStart(2, '0');
  return out;
}

function base64ToBytes(b64) {
  const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
  const clean = String(b64 || '').replace(/[^A-Za-z0-9+/=]/g, '');
  const out = [];
  for (let i = 0; i < clean.length; i += 4) {
    const a = chars.indexOf(clean[i]);
    const b = chars.indexOf(clean[i + 1]);
    const c = clean[i + 2] === '=' ? -1 : chars.indexOf(clean[i + 2]);
    const d = clean[i + 3] === '=' ? -1 : chars.indexOf(clean[i + 3]);
    out.push((a << 2) | (b >> 4));
    if (c >= 0) out.push(((b & 15) << 4) | (c >> 2));
    if (d >= 0) out.push(((c & 3) << 6) | d);
  }
  return new Uint8Array(out);
}

function bytesToBase64(bytes) {
  const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
  let out = '';
  for (let i = 0; i < bytes.length; i += 3) {
    const a = bytes[i];
    const b = i + 1 < bytes.length ? bytes[i + 1] : 0;
    const c = i + 2 < bytes.length ? bytes[i + 2] : 0;
    out += chars[a >> 2];
    out += chars[((a & 3) << 4) | (b >> 4)];
    out += i + 1 < bytes.length ? chars[((b & 15) << 2) | (c >> 6)] : '=';
    out += i + 2 < bytes.length ? chars[c & 63] : '=';
  }
  return out;
}

function parseInputBytes(input) {
  if (input instanceof Uint8Array) return input;
  return toBytes(input);
}

const aes = {
  encryptCbc(plaintext, key, iv) {
    const cipher = cbc(parseInputBytes(key), parseInputBytes(iv));
    return bytesToBase64(cipher.encrypt(parseInputBytes(plaintext)));
  },
  decryptCbc(ciphertextBase64, key, iv) {
    const cipher = cbc(parseInputBytes(key), parseInputBytes(iv));
    return fromBytes(cipher.decrypt(base64ToBytes(ciphertextBase64)));
  },
  encryptEcb(plaintext, key) {
    const cipher = ecb(parseInputBytes(key));
    return bytesToBase64(cipher.encrypt(parseInputBytes(plaintext)));
  },
  decryptEcb(ciphertextBase64, key) {
    const cipher = ecb(parseInputBytes(key));
    return fromBytes(cipher.decrypt(base64ToBytes(ciphertextBase64)));
  },
  cbc,
  ecb,
  hexToBytes,
  bytesToHex,
  base64ToBytes,
  bytesToBase64,
};

globalThis.__yomuLnLibs = {
  cheerio,
  htmlparser2,
  dayjs,
  aes,
};
