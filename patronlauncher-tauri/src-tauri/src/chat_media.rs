//! Oyun içi sohbet görselleri. Emojiler: oyunun yazı tipinde renkli emoji olmadığından Twemoji atlası (CC-BY 4.0,
//! resources/emoji) oyuna köprüden verilir. GIF'ler: launcher GIF'i sitenin vekilinden indirir, kareleri birleştirip küçültür ve tek bir dikey
//! PNG şerit olarak oyuna verir. Oyun böylece ağa çıkmaz, eski Java sürümlerindeki GIF çözücü farkları ve boyut
//! sınırları sorun olmaz; GIF sağlayıcısı oyuncunun adresini görmez (indirme her zaman patronlauncher.net'ten).
use anyhow::{Context, Result, ensure};
use base64::{Engine, engine::general_purpose::STANDARD};
use image::{AnimationDecoder, ImageFormat, RgbaImage, codecs::gif::GifDecoder, imageops};
use serde_json::{Value, json};
use std::{io::Cursor, sync::OnceLock};

const EMOJI_ATLAS: &[u8] = include_bytes!("../resources/emoji/atlas.png");
const EMOJI_INDEX: &str = include_str!("../resources/emoji/index.txt");

/// { png: atlas (base64), names: Twemoji dosya adları (atlastaki sırayla), cols, cell }.
pub fn emoji_atlas() -> &'static Value {
    static ATLAS: OnceLock<Value> = OnceLock::new();
    ATLAS.get_or_init(|| {
        let (cols, cell, names) = parse_index(EMOJI_INDEX);
        json!({ "png": STANDARD.encode(EMOJI_ATLAS), "names": names, "cols": cols, "cell": cell })
    })
}

/// Başlık satırı "# ... cell 32, columns 45"; sonrası her satırda bir dosya adı.
fn parse_index(text: &str) -> (u32, u32, Vec<&str>) {
    let header = text.lines().next().unwrap_or("");
    let num = |word: &str| {
        header.split(word).nth(1).and_then(|r| r.trim_start().split(|c: char| !c.is_ascii_digit()).next()).and_then(|n| n.parse().ok())
    };
    let names = text.lines().skip(1).map(str::trim).filter(|l| !l.is_empty()).collect();
    (num("columns").unwrap_or(1), num("cell").unwrap_or(32), names)
}

/// Oyundaki çizimle aynı sınırlar: en fazla 48 kare, kare en fazla 160×120.
const MAX_FRAMES: usize = 48;
const MAX_W: u32 = 160;
const MAX_H: u32 = 120;
/// Çözmeden önce reddedilen boyut (bellek tüketen GIF'lere karşı).
const MAX_SIDE: u32 = 1024;
const MAX_PIXELS: u64 = 1024 * 1024;

/// İzinli adresten (sitenin GIF vekili) GIF'i indirip şeride çevirir.
pub fn strip_from_url(url: &str) -> Result<Value> {
    let image = crate::mod_images::fetch_sniffed(url)?;
    ensure!(image.mime == "image/gif", "GIF değil");
    strip(&STANDARD.decode(image.data)?)
}

/// GIF → { png: dikey şerit (base64), w, h, ends: her karenin bittiği an (ms, birikimli) }.
pub fn strip(bytes: &[u8]) -> Result<Value> {
    let (sw, sh) = image::ImageReader::with_format(Cursor::new(bytes), ImageFormat::Gif).into_dimensions()?;
    ensure!(
        sw > 0 && sh > 0 && sw <= MAX_SIDE && sh <= MAX_SIDE && sw as u64 * sh as u64 <= MAX_PIXELS,
        "GIF çok büyük"
    );
    let scale = (MAX_W as f32 / sw as f32).min(MAX_H as f32 / sh as f32).min(1.0);
    let w = ((sw as f32 * scale).round() as u32).max(1);
    let h = ((sh as f32 * scale).round() as u32).max(1);
    let decoder = GifDecoder::new(Cursor::new(bytes)).context("GIF açılamadı")?;
    let mut frames = Vec::new();
    let mut ends = Vec::new();
    let mut time = 0u32;
    for frame in decoder.into_frames().take(MAX_FRAMES) {
        let frame = frame.context("GIF karesi okunamadı")?;
        let (num, den) = frame.delay().numer_denom_ms();
        let ms = if den == 0 { 0 } else { num / den };
        // Tarayıcılar gibi: 10 ms ve altı gecikme 100 ms sayılır.
        time += if ms <= 10 { 100 } else { ms };
        ends.push(time);
        let canvas = frame.into_buffer();
        frames.push(if (w, h) == canvas.dimensions() { canvas } else { imageops::resize(&canvas, w, h, imageops::FilterType::Triangle) });
    }
    ensure!(!frames.is_empty(), "GIF boş");
    let mut out = RgbaImage::new(w, h * frames.len() as u32);
    for (i, f) in frames.iter().enumerate() {
        imageops::replace(&mut out, f, 0, (i as u32 * h) as i64);
    }
    let mut png = Cursor::new(Vec::new());
    out.write_to(&mut png, ImageFormat::Png)?;
    Ok(json!({ "png": STANDARD.encode(png.into_inner()), "w": w, "h": h, "ends": ends }))
}

#[cfg(test)]
mod tests {
    use super::*;
    use image::{Delay, Frame, Rgba, codecs::gif::GifEncoder};

    fn gif(w: u32, h: u32, frames: &[(u8, u32)]) -> Vec<u8> {
        let mut bytes = Vec::new();
        {
            let mut enc = GifEncoder::new(&mut bytes);
            for &(shade, ms) in frames {
                let img = RgbaImage::from_pixel(w, h, Rgba([shade, 0, 0, 255]));
                enc.encode_frame(Frame::from_parts(img, 0, 0, Delay::from_numer_denom_ms(ms, 1))).unwrap();
            }
        }
        bytes
    }

    #[test]
    fn emoji_atlas_matches_its_index() {
        let (cols, cell, names) = parse_index(EMOJI_INDEX);
        assert_eq!((cols, cell), (45, 32));
        assert!(names.len() > 1800 && names.contains(&"1f600") && names.contains(&"2764"));
        let img = image::load_from_memory(EMOJI_ATLAS).unwrap();
        assert_eq!(img.width(), cols * cell);
        assert!(img.height() >= (names.len() as u32).div_ceil(cols) * cell);
        assert_eq!(emoji_atlas()["names"].as_array().unwrap().len(), names.len());
    }

    #[test]
    fn frames_are_stacked_with_cumulative_end_times() {
        let v = strip(&gif(20, 10, &[(10, 50), (200, 0), (90, 120)])).unwrap();
        assert_eq!((v["w"].as_u64(), v["h"].as_u64()), (Some(20), Some(10)));
        // 0 ms gecikme 100 ms sayılır.
        assert_eq!(v["ends"], json!([50, 150, 270]));
        let png = image::load_from_memory(&STANDARD.decode(v["png"].as_str().unwrap()).unwrap()).unwrap().to_rgba8();
        assert_eq!(png.dimensions(), (20, 30));
        assert!(png.get_pixel(5, 15)[0] > 150);
    }

    #[test]
    fn large_frames_are_scaled_down_keeping_aspect() {
        let v = strip(&gif(400, 100, &[(1, 100)])).unwrap();
        assert_eq!((v["w"].as_u64(), v["h"].as_u64()), (Some(160), Some(40)));
    }

    #[test]
    fn oversized_and_invalid_input_is_rejected() {
        assert!(strip(&gif(1100, 10, &[(1, 100)])).is_err());
        assert!(strip(b"not a gif").is_err());
    }

    #[test]
    fn frame_count_is_capped() {
        let frames: Vec<(u8, u32)> = (0..60).map(|i| (i as u8, 20)).collect();
        assert_eq!(strip(&gif(4, 4, &frames)).unwrap()["ends"].as_array().unwrap().len(), MAX_FRAMES);
    }
}
