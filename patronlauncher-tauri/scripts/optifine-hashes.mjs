// OptiFine dosyalarının SHA-1 listesi: node scripts/optifine-hashes.mjs [--verify]
// OptiFine'ın API'si olmadığı için dosyalar BMCLAPI aynasından iner. Launcher yalnızca bu listedeki özetlerle eşleşen dosyayı
// çalıştırır; ayna sonradan ele geçirilse ya da bir dosyayı değiştirse bile kurulum reddedilir.
// Kural: listedeki bir özet asla değişmez. Ayna farklı bir özet verirse betik durur ve elle bakmak gerekir.
// --verify: resmî siteden alınan bağımsız özetlerle (nixpkgs) karşılaştırır; o sürümleri indirir.
// Liste iki yere yazılır: launcher'a gömülen dosya ve sitenin sunduğu kopya (yeni sürüm, launcher güncellemesi olmadan eklenebilir).
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const LIST = join(ROOT, 'src-tauri/resources/optifine.json');
const SITE = join(ROOT, '../../PatronLauncherWeb/public');
const MIRROR = 'https://bmclapi2.bangbang93.com';
const NIX = 'https://raw.githubusercontent.com/NixOS/nixpkgs/master/pkgs/by-name/op/optifine/versions.json';
/**
 * OptiFine bazen bir dosyayı aynı adla yeniden yükler; ayna ilk halini tutar. Resmî dosyadan farkı elle incelenmiş olanlar:
 * 1.19.4 I4: yalnızca buildof.txt ve changelog.txt farklı. 1.21.11 J9: ek olarak GameRenderer'daki "yeni sürüm" iletisinin metni
 * (iki yama da oyuna uygulanıp sınıflar javap ile karşılaştırıldı; komutlar aynı).
 */
const REVIEWED = {
  '1.19.4_HD_U_I4': '253e9d29c6826c134fbdeea074d1d91c3410225c',
  '1.21.11_HD_U_J9': 'cee35b83c75da33dc07ffbb344386cae5cdc5c5b',
};
const headers = { 'user-agent': 'PatronLauncher/1' };
const PART = /^[A-Za-z0-9_]+$/;

const known = existsSync(LIST) ? JSON.parse(readFileSync(LIST, 'utf8')) : {};

async function retry(work) {
  for (let i = 0; ; i++) {
    try {
      return await work();
    } catch (e) {
      if (i === 3) throw e;
      await new Promise((r) => setTimeout(r, 1000 * 2 ** i));
    }
  }
}
async function each(items, workers, work) {
  const queue = [...items];
  await Promise.all(Array.from({ length: workers }, async () => {
    while (queue.length) await work(queue.shift());
  }));
}
async function download(url) {
  const res = await fetch(url, { headers, signal: AbortSignal.timeout(90_000) });
  if (!res.ok) throw new Error(`${url}: ${res.status}`);
  return Buffer.from(await res.arrayBuffer());
}
const digest = (kind, bytes) => createHash(kind).update(bytes).digest('hex');
/**
 * Aynanın düğüme yönlendirdiği adreste dosyanın özeti bulunur: /download/<özet>. Yeni dosyalarda SHA-1'dir; eskilerde (1.17.1 ve
 * öncesi) MD5'tir, o dosya indirilip MD5'i denetlenir ve SHA-1'i hesaplanır. Aynada artık bulunmayan dosya null döner.
 */
async function mirrorHash({ mcversion, filename }) {
  let url = `${MIRROR}/maven/com/optifine/${mcversion}/${encodeURIComponent(filename)}`;
  for (let i = 0; i < 5; i++) {
    const res = await fetch(url, { headers, redirect: 'manual', signal: AbortSignal.timeout(20_000) });
    const location = res.headers.get('location');
    await res.body?.cancel();
    if (res.status === 404) return null;
    if (!location) throw new Error(`${url}: ${res.status}`);
    url = new URL(location, url).href;
    const hash = /^\/download\/([0-9a-f]{40}|[0-9a-f]{32})$/i.exec(new URL(url).pathname)?.[1].toLowerCase();
    if (hash?.length === 40) return hash;
    if (hash) {
      const bytes = await download(url);
      if (digest('md5', bytes) !== hash) throw new Error(`${filename}: the file does not match its MD5`);
      return digest('sha1', bytes);
    }
  }
  throw new Error(`${url}: too many redirects`);
}
/** Nix'in base32 yazımı → onaltılık. */
function nixHex(text) {
  const chars = '0123456789abcdfghijklmnpqrsvwxyz';
  const out = Buffer.alloc(32);
  [...text].reverse().forEach((c, n) => {
    const digit = chars.indexOf(c);
    const bit = n * 5;
    const byte = bit >> 3;
    out[byte] |= (digit << (bit & 7)) & 0xff;
    if (byte < 31) out[byte + 1] |= digit >> (8 - (bit & 7));
  });
  return out.toString('hex');
}

const entries = await retry(async () => (await fetch(`${MIRROR}/optifine/versionList`, { headers })).json());
const valid = entries.filter((e) => /^[\w.-]{1,32}$/.test(e.mcversion) && PART.test(e.type) && PART.test(e.patch));
const wanted = valid.filter((e) => !known[e.mcversion]?.[`${e.type}+${e.patch}`]);
console.log(`${entries.length} files on the mirror, ${wanted.length} new`);
const list = structuredClone(known);
const failed = [];
let gone = 0;
// Ayna yavaşsa beş dakikada durur; bulunanlar yazılır, betik yeniden çalıştırılınca kaldığı yerden sürer.
const until = Date.now() + 300_000;
await each(wanted, 6, async (e) => {
  try {
    if (Date.now() > until) throw new Error('out of time');
    const hash = await retry(() => mirrorHash(e));
    if (hash) (list[e.mcversion] ??= {})[`${e.type}+${e.patch}`] = hash;
    else gone++;
  } catch (error) {
    failed.push(`${e.filename}: ${error.cause?.code ?? error.message}`);
  }
});
if (gone) console.log(`${gone} listed files are no longer on the mirror`);

function save() {
  const sorted = Object.fromEntries(Object.keys(list).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })).map((mc) => [
    mc,
    Object.fromEntries(Object.entries(list[mc]).sort(([a], [b]) => a.localeCompare(b, 'en', { numeric: true }))),
  ]));
  const text = JSON.stringify(sorted, null, 1) + '\n';
  writeFileSync(LIST, text);
  if (existsSync(SITE)) writeFileSync(join(SITE, 'optifine.json'), text);
  console.log(`${Object.values(sorted).reduce((n, v) => n + Object.keys(v).length, 0)} hashes written`);
}
save();

if (process.argv.includes('--verify')) {
  const official = Object.values(await (await fetch(NIX, { headers })).json());
  const nix = [...new Map(official.map((v) => [v.version, v])).values()];
  let same = 0;
  const wrong = [];
  await each(nix, 6, async ({ version, sha256 }) => {
    const [mc, ...rest] = version.split('_');
    const patch = rest.pop();
    const key = `${rest.join('_')}+${patch}`;
    const bytes = await retry(() => download(`${MIRROR}/optifine/${mc}/${rest.join('_')}/${patch}`));
    const sha1 = digest('sha1', bytes);
    const ok = sha1 === list[mc]?.[key] && (digest('sha256', bytes) === nixHex(sha256) || sha1 === REVIEWED[version]);
    if (ok) same++;
    else {
      wrong.push(version);
      delete list[mc]?.[key];
    }
  });
  console.log(`verified against the official files: ${same}/${nix.length} (${Object.keys(REVIEWED).length} re-uploaded files were reviewed by hand)`);
  if (wrong.length) {
    save();
    console.error('MISMATCH, removed from the list:', wrong.join(', '));
    process.exit(1);
  }
}

if (failed.length) {
  console.error(`${failed.length} could not be read (run again):\n${failed.slice(0, 5).join('\n')}`);
  process.exit(1);
}
