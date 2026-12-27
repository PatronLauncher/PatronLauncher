// OptiFine dosyalarının SHA-1 listesi: node scripts/optifine-hashes.mjs [--verify] [--accept <sürüm>=<sha1> ...]
// OptiFine'ın API'si olmadığı için dosyalar BMCLAPI aynasından iner. Launcher yalnızca bu listedeki özetlerle eşleşen dosyayı
// çalıştırır; ayna sonradan ele geçirilse ya da bir dosyayı değiştirse bile kurulum reddedilir.
// Kural: listedeki bir özet asla değişmez. Ayna farklı bir özet verirse betik durur ve elle bakmak gerekir.
// Yeni dosya indirilir ve resmî siteden alınan bağımsız özetle (nixpkgs) karşılaştırılır; tutmazsa hiçbir şey yazılmaz. Orada henüz
// olmayan sürüm listeye girmez, yalnızca özeti yazdırılır: dosya optifine.net'ten elle indirilir ve o dosyanın özeti --accept ile verilir
// (ör. --accept 1.21.12_HD_U_J9=<sha1>). Aynadaki dosya tam bu özeti vermiyorsa yine eklenmez.
// --verify: listenin nixpkgs'te bulunan bütün eski kayıtlarını da yeniden indirip karşılaştırır.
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
 * Dosyayı indirir. Aynanın düğüme yönlendirdiği adreste dosyanın özeti bulunur: /download/<özet>. Yeni dosyalarda SHA-1, eskilerde
 * (1.17.1 ve öncesi) MD5'tir; yalnızca indirmenin bozulmadığını gösterir. Aynada artık bulunmayan dosya null döner.
 */
async function mirrorFile({ mcversion, filename }) {
  let url = `${MIRROR}/maven/com/optifine/${mcversion}/${encodeURIComponent(filename)}`;
  for (let i = 0; i < 5; i++) {
    const res = await fetch(url, { headers, redirect: 'manual', signal: AbortSignal.timeout(20_000) });
    const location = res.headers.get('location');
    await res.body?.cancel();
    if (res.status === 404) return null;
    if (!location) throw new Error(`${url}: ${res.status}`);
    url = new URL(location, url).href;
    const hash = /^\/download\/([0-9a-f]{40}|[0-9a-f]{32})$/i.exec(new URL(url).pathname)?.[1].toLowerCase();
    if (hash) {
      const bytes = await download(url);
      if (digest(hash.length === 40 ? 'sha1' : 'md5', bytes) !== hash) throw new Error(`${filename}: the file does not match its hash`);
      return bytes;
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

/** Bağımsız özetler: "1.21.1_HD_U_J1" → SHA-256. */
const official = new Map(Object.values(await retry(async () => (await fetch(NIX, { headers })).json())).map((v) => [v.version, nixHex(v.sha256)]));
const matches = (version, bytes) =>
  digest('sha256', bytes) === official.get(version) || (version in REVIEWED && digest('sha1', bytes) === REVIEWED[version]);
/** Elle onaylananlar: "sürüm=sha1". */
const approved = new Set(process.argv.slice(2).filter((a) => /^[\w.-]+=[0-9a-f]{40}$/i.test(a)).map((a) => a.replace(/[^=]+$/, (h) => h.toLowerCase())));
if (process.argv.includes('--accept') && !approved.size) {
  console.error('Usage: --accept <version>=<sha1> ...');
  process.exit(1);
}

const entries = await retry(async () => (await fetch(`${MIRROR}/optifine/versionList`, { headers })).json());
const valid = entries.filter((e) => /^[\w.-]{1,32}$/.test(e.mcversion) && PART.test(e.type) && PART.test(e.patch) && /^[\w.-]+\.jar$/.test(e.filename));
const wanted = valid.filter((e) => !known[e.mcversion]?.[`${e.type}+${e.patch}`]);
console.log(`${entries.length} files on the mirror, ${wanted.length} new`);
const list = structuredClone(known);
const failed = [];
const wrong = [];
const pending = [];
let gone = 0;
// Ayna yavaşsa beş dakikada durur; bulunanlar yazılır, betik yeniden çalıştırılınca kaldığı yerden sürer.
const until = Date.now() + 300_000;
await each(wanted, 6, async (e) => {
  try {
    if (Date.now() > until) throw new Error('out of time');
    const bytes = await retry(() => mirrorFile(e));
    if (!bytes) return void gone++;
    const version = `${e.mcversion}_${e.type}_${e.patch}`;
    const sha1 = digest('sha1', bytes);
    if (official.has(version) && !matches(version, bytes)) wrong.push(version);
    else if (!official.has(version) && !approved.has(`${version}=${sha1}`)) pending.push(`${version}=${sha1}`);
    else {
      if (!official.has(version)) console.log(`approved by hand: ${version}=${sha1}`);
      (list[e.mcversion] ??= {})[`${e.type}+${e.patch}`] = sha1;
    }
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
if (process.argv.includes('--verify')) {
  let same = 0;
  await each(official.keys(), 6, async (version) => {
    const [mc, ...rest] = version.split('_');
    const patch = rest.pop();
    const bytes = await retry(() => download(`${MIRROR}/optifine/${mc}/${rest.join('_')}/${patch}`));
    if (digest('sha1', bytes) === list[mc]?.[`${rest.join('_')}+${patch}`] && matches(version, bytes)) same++;
    else wrong.push(version);
  });
  console.log(`verified against the official files: ${same}/${official.size} (${Object.keys(REVIEWED).length} re-uploaded files were reviewed by hand)`);
}

if (wrong.length) {
  console.error('MISMATCH with the official files, nothing was written:', [...new Set(wrong)].join(', '));
  process.exit(1);
}
save();
if (pending.length) console.log(`${pending.length} new files have no independent hash yet and were NOT added (compare with the file from optifine.net, then --accept <version>=<sha1>):\n${pending.join('\n')}`);

if (failed.length) {
  console.error(`${failed.length} could not be read (run again):\n${failed.slice(0, 5).join('\n')}`);
  process.exit(1);
}
