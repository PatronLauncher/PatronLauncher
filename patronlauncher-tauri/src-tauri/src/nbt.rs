//! Sıkıştırılmamış NBT okuyucu/yazıcı (Minecraft `servers.dat`). Tüm etiket türlerini gidiş-dönüş korur.
use anyhow::{Result, bail, ensure};

#[derive(Debug, Clone, PartialEq)]
pub enum Tag {
    End,
    Byte(i8),
    Short(i16),
    Int(i32),
    Long(i64),
    Float(f32),
    Double(f64),
    ByteArray(Vec<i8>),
    String(String),
    /// Öğe türü + öğeler (boş listede tür korunur).
    List(u8, Vec<Tag>),
    Compound(Vec<(String, Tag)>),
    IntArray(Vec<i32>),
    LongArray(Vec<i64>),
}

const MAX_DEPTH: usize = 64;

struct Reader<'a> {
    bytes: &'a [u8],
    at: usize,
}
impl Reader<'_> {
    fn take(&mut self, n: usize) -> Result<&[u8]> {
        ensure!(self.bytes.len() - self.at >= n, "NBT dosyası eksik");
        let slice = &self.bytes[self.at..self.at + n];
        self.at += n;
        Ok(slice)
    }
    fn array<const N: usize>(&mut self) -> Result<[u8; N]> {
        Ok(self.take(N)?.try_into().expect("uzunluk"))
    }
    fn u8(&mut self) -> Result<u8> {
        Ok(self.take(1)?[0])
    }
    fn len(&mut self, item: usize) -> Result<usize> {
        let n = i32::from_be_bytes(self.array()?);
        ensure!(n >= 0, "NBT uzunluğu geçersiz");
        let n = n as usize;
        ensure!(n.saturating_mul(item) <= self.bytes.len() - self.at, "NBT dosyası eksik");
        Ok(n)
    }
    fn string(&mut self) -> Result<String> {
        let n = u16::from_be_bytes(self.array()?) as usize;
        decode_mutf8(self.take(n)?)
    }
    fn payload(&mut self, kind: u8, depth: usize) -> Result<Tag> {
        ensure!(depth <= MAX_DEPTH, "NBT çok derin");
        Ok(match kind {
            1 => Tag::Byte(self.u8()? as i8),
            2 => Tag::Short(i16::from_be_bytes(self.array()?)),
            3 => Tag::Int(i32::from_be_bytes(self.array()?)),
            4 => Tag::Long(i64::from_be_bytes(self.array()?)),
            5 => Tag::Float(f32::from_be_bytes(self.array()?)),
            6 => Tag::Double(f64::from_be_bytes(self.array()?)),
            7 => {
                let n = self.len(1)?;
                Tag::ByteArray(self.take(n)?.iter().map(|b| *b as i8).collect())
            }
            8 => Tag::String(self.string()?),
            9 => {
                let item = self.u8()?;
                let n = self.len(1)?;
                ensure!(n == 0 || item != 0, "NBT listesi geçersiz");
                let mut list = Vec::with_capacity(n);
                for _ in 0..n {
                    list.push(self.payload(item, depth + 1)?);
                }
                Tag::List(item, list)
            }
            10 => {
                let mut fields = vec![];
                loop {
                    let kind = self.u8()?;
                    if kind == 0 {
                        break;
                    }
                    let name = self.string()?;
                    fields.push((name, self.payload(kind, depth + 1)?));
                }
                Tag::Compound(fields)
            }
            11 => {
                let n = self.len(4)?;
                Tag::IntArray((0..n).map(|_| self.array().map(i32::from_be_bytes)).collect::<Result<_>>()?)
            }
            12 => {
                let n = self.len(8)?;
                Tag::LongArray((0..n).map(|_| self.array().map(i64::from_be_bytes)).collect::<Result<_>>()?)
            }
            other => bail!("Bilinmeyen NBT türü {other}"),
        })
    }
}

/// Java'nın değiştirilmiş UTF-8'i: `\0` iki bayt (C0 80), ek düzlem karakterleri vekil çiftleri olarak yazılır.
fn decode_mutf8(bytes: &[u8]) -> Result<String> {
    if let Ok(s) = std::str::from_utf8(bytes) {
        return Ok(s.to_owned());
    }
    // C0 80 ve vekil çiftleri (CESU-8) çözülür.
    let mut units: Vec<u16> = vec![];
    let mut i = 0;
    while i < bytes.len() {
        let b = bytes[i];
        let (unit, size) = if b < 0x80 {
            (b as u16, 1)
        } else if b & 0xE0 == 0xC0 && i + 1 < bytes.len() {
            ((((b & 0x1F) as u16) << 6) | (bytes[i + 1] & 0x3F) as u16, 2)
        } else if b & 0xF0 == 0xE0 && i + 2 < bytes.len() {
            (
                (((b & 0x0F) as u16) << 12) | (((bytes[i + 1] & 0x3F) as u16) << 6) | (bytes[i + 2] & 0x3F) as u16,
                3,
            )
        } else {
            bail!("NBT metni okunamadı");
        };
        units.push(unit);
        i += size;
    }
    String::from_utf16(&units).map_err(|_| anyhow::anyhow!("NBT metni okunamadı"))
}

fn encode_mutf8(s: &str, out: &mut Vec<u8>) {
    let mut bytes = vec![];
    for unit in s.encode_utf16() {
        match unit {
            0x01..=0x7F => bytes.push(unit as u8),
            0x00 | 0x80..=0x7FF => {
                bytes.push(0xC0 | (unit >> 6) as u8);
                bytes.push(0x80 | (unit & 0x3F) as u8);
            }
            _ => {
                bytes.push(0xE0 | (unit >> 12) as u8);
                bytes.push(0x80 | ((unit >> 6) & 0x3F) as u8);
                bytes.push(0x80 | (unit & 0x3F) as u8);
            }
        }
    }
    out.extend_from_slice(&(bytes.len().min(u16::MAX as usize) as u16).to_be_bytes());
    out.extend_from_slice(&bytes[..bytes.len().min(u16::MAX as usize)]);
}

fn kind(tag: &Tag) -> u8 {
    match tag {
        Tag::End => 0,
        Tag::Byte(_) => 1,
        Tag::Short(_) => 2,
        Tag::Int(_) => 3,
        Tag::Long(_) => 4,
        Tag::Float(_) => 5,
        Tag::Double(_) => 6,
        Tag::ByteArray(_) => 7,
        Tag::String(_) => 8,
        Tag::List(..) => 9,
        Tag::Compound(_) => 10,
        Tag::IntArray(_) => 11,
        Tag::LongArray(_) => 12,
    }
}

fn payload(tag: &Tag, out: &mut Vec<u8>) {
    match tag {
        Tag::End => {}
        Tag::Byte(v) => out.push(*v as u8),
        Tag::Short(v) => out.extend_from_slice(&v.to_be_bytes()),
        Tag::Int(v) => out.extend_from_slice(&v.to_be_bytes()),
        Tag::Long(v) => out.extend_from_slice(&v.to_be_bytes()),
        Tag::Float(v) => out.extend_from_slice(&v.to_be_bytes()),
        Tag::Double(v) => out.extend_from_slice(&v.to_be_bytes()),
        Tag::ByteArray(v) => {
            out.extend_from_slice(&(v.len() as i32).to_be_bytes());
            out.extend(v.iter().map(|b| *b as u8));
        }
        Tag::String(s) => encode_mutf8(s, out),
        Tag::List(item, list) => {
            out.push(*item);
            out.extend_from_slice(&(list.len() as i32).to_be_bytes());
            for tag in list {
                payload(tag, out);
            }
        }
        Tag::Compound(fields) => {
            for (name, tag) in fields {
                out.push(kind(tag));
                encode_mutf8(name, out);
                payload(tag, out);
            }
            out.push(0);
        }
        Tag::IntArray(v) => {
            out.extend_from_slice(&(v.len() as i32).to_be_bytes());
            for n in v {
                out.extend_from_slice(&n.to_be_bytes());
            }
        }
        Tag::LongArray(v) => {
            out.extend_from_slice(&(v.len() as i32).to_be_bytes());
            for n in v {
                out.extend_from_slice(&n.to_be_bytes());
            }
        }
    }
}

/// Kök etiketi okur: (kök adı, kök compound).
pub fn read(bytes: &[u8]) -> Result<(String, Tag)> {
    let mut r = Reader { bytes, at: 0 };
    ensure!(r.u8()? == 10, "NBT kökü compound değil");
    let name = r.string()?;
    let tag = r.payload(10, 0)?;
    Ok((name, tag))
}

/// Kök compound'u NBT baytlarına yazar.
pub fn write(name: &str, tag: &Tag) -> Vec<u8> {
    let mut out = vec![kind(tag)];
    encode_mutf8(name, &mut out);
    payload(tag, &mut out);
    out
}

fn servers(root: &Tag) -> &[Tag] {
    match root {
        Tag::Compound(fields) => match fields.iter().find(|(k, _)| k == "servers") {
            Some((_, Tag::List(_, list))) => list,
            _ => &[],
        },
        _ => &[],
    }
}

/// Karşılaştırma anahtarı: kırpılmış, küçük harf, varsayılan port atılmış adres.
fn address(server: &Tag) -> Option<String> {
    let Tag::Compound(fields) = server else { return None };
    let Some((_, Tag::String(ip))) = fields.iter().find(|(k, _)| k == "ip") else { return None };
    let ip = ip.trim().to_lowercase();
    Some(ip.strip_suffix(":25565").map(str::to_owned).unwrap_or(ip))
}

/// `servers.dat` içindeki sunucu sayısı.
pub fn server_count(bytes: &[u8]) -> Result<usize> {
    Ok(servers(&read(bytes)?.1).len())
}

/// Kaynaktaki sunucuları hedefe ekler; aynı adres iki kez eklenmez. (yeni dosya, eklenen sayısı)
pub fn merge_servers(target: Option<&[u8]>, source: &[u8]) -> Result<(Vec<u8>, usize)> {
    let (_, source) = read(source)?;
    let (name, mut root) = match target {
        Some(bytes) => read(bytes)?,
        None => (String::new(), Tag::Compound(vec![])),
    };
    let mut known: Vec<String> = servers(&root).iter().filter_map(address).collect();
    let mut added = vec![];
    for server in servers(&source) {
        let Some(key) = address(server) else { continue };
        if !known.contains(&key) {
            known.push(key);
            added.push(server.clone());
        }
    }
    let count = added.len();
    let Tag::Compound(fields) = &mut root else { bail!("NBT kökü compound değil") };
    match fields.iter_mut().find(|(k, _)| k == "servers") {
        Some((_, Tag::List(item, list))) => {
            *item = 10;
            list.extend(added);
        }
        Some((_, other)) => *other = Tag::List(10, added),
        None => fields.push(("servers".into(), Tag::List(10, added))),
    }
    Ok((write(&name, &root), count))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn server(name: &str, ip: &str) -> Tag {
        Tag::Compound(vec![
            ("name".into(), Tag::String(name.into())),
            ("ip".into(), Tag::String(ip.into())),
            ("acceptTextures".into(), Tag::Byte(1)),
        ])
    }
    fn servers_file(list: Vec<Tag>) -> Vec<u8> {
        write("", &Tag::Compound(vec![("servers".into(), Tag::List(10, list))]))
    }
    fn ips(bytes: &[u8]) -> Vec<String> {
        let (_, Tag::Compound(root)) = read(bytes).unwrap() else { panic!() };
        let Some((_, Tag::List(_, list))) = root.iter().find(|(k, _)| k == "servers") else { panic!() };
        list.iter()
            .map(|s| match s {
                Tag::Compound(f) => match f.iter().find(|(k, _)| k == "ip") {
                    Some((_, Tag::String(ip))) => ip.clone(),
                    _ => panic!(),
                },
                _ => panic!(),
            })
            .collect()
    }

    #[test]
    fn round_trip_preserves_all_tags() {
        let tag = Tag::Compound(vec![
            ("b".into(), Tag::Byte(-3)),
            ("s".into(), Tag::Short(-300)),
            ("i".into(), Tag::Int(70_000)),
            ("l".into(), Tag::Long(-1 << 40)),
            ("f".into(), Tag::Float(1.5)),
            ("d".into(), Tag::Double(-2.25)),
            ("ba".into(), Tag::ByteArray(vec![1, -1, 0])),
            ("str".into(), Tag::String("Türkçe ğüş \u{0} ✓".into())),
            ("empty".into(), Tag::List(0, vec![])),
            ("ints".into(), Tag::List(3, vec![Tag::Int(1), Tag::Int(2)])),
            ("c".into(), Tag::Compound(vec![("x".into(), Tag::String("y".into()))])),
            ("ia".into(), Tag::IntArray(vec![1, -2])),
            ("la".into(), Tag::LongArray(vec![i64::MAX])),
        ]);
        let bytes = write("root", &tag);
        let (name, back) = read(&bytes).unwrap();
        assert_eq!(name, "root");
        assert_eq!(back, tag);
        assert_eq!(write(&name, &back), bytes);
    }

    #[test]
    fn merge_skips_same_address() {
        let target = servers_file(vec![server("Mine", "Play.Example.net:25565")]);
        let source = servers_file(vec![server("Same", "play.example.net"), server("New", "other.net")]);
        let (merged, added) = merge_servers(Some(&target), &source).unwrap();
        assert_eq!(added, 1);
        assert_eq!(ips(&merged), ["Play.Example.net:25565", "other.net"]);
        assert_eq!(server_count(&merged).unwrap(), 2);
    }

    #[test]
    fn merge_without_target_copies_source() {
        let source = servers_file(vec![server("A", "a.net"), server("B", "b.net")]);
        let (merged, added) = merge_servers(None, &source).unwrap();
        assert_eq!(added, 2);
        assert_eq!(ips(&merged), ["a.net", "b.net"]);
    }

    #[test]
    fn truncated_file_is_error() {
        let bytes = servers_file(vec![server("A", "a.net")]);
        assert!(read(&bytes[..bytes.len() - 3]).is_err());
        assert!(server_count(&[10, 0]).is_err());
        assert!(read(&[]).is_err());
    }
}
