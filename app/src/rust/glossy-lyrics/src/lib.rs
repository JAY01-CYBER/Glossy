//! Glossy Lyrics Processing - High-performance lyrics parsing and transliteration in Rust
//! Ported from Kotlin LyricsUtils

use jni::objects::{JClass, JObject, JString, JByteArray};
use jni::sys::{jboolean, jint, jlong, jstring};
use jni::JNIEnv;
use regex::Regex;
use std::collections::HashMap;
use std::sync::OnceLock;

// ============================================================================
// Data structures matching Kotlin LyricsEntry and WordTimestamp
// ============================================================================

#[derive(Debug, Clone, PartialEq)]
pub struct WordTimestamp {
    pub start_time: f64,
    pub end_time: f64,
    pub word: String,
    pub has_trailing_space: bool,
}

#[derive(Debug, Clone, PartialEq)]
pub struct LyricsEntry {
    pub time: i64,           // milliseconds
    pub text: String,
    pub words: Option<Vec<WordTimestamp>>,
    pub agent: Option<String>,
    pub is_background: bool,
}

impl LyricsEntry {
    pub fn new(time: i64, text: String) -> Self {
        Self {
            time,
            text,
            words: None,
            agent: None,
            is_background: false,
        }
    }
}

// ============================================================================
// Regex patterns (compiled once)
// ============================================================================

static LRC_STAMP_PATTERN: OnceLock<Regex> = OnceLock::new();
static LRC_STAMP_INLINE: OnceLock<Regex> = OnceLock::new();
static LINE_REGEX: OnceLock<Regex> = OnceLock::new();
static TIME_REGEX: OnceLock<Regex> = OnceLock::new();
static RICH_SYNC_LINE_REGEX: OnceLock<Regex> = OnceLock::new();
static RICH_SYNC_WORD_REGEX: OnceLock<Regex> = OnceLock::new();
static PAXSENIX_AGENT_LINE_REGEX: OnceLock<Regex> = OnceLock::new();
static PAXSENIX_BG_LINE_REGEX: OnceLock<Regex> = OnceLock::new();
static AGENT_REGEX: OnceLock<Regex> = OnceLock::new();
static BACKGROUND_REGEX: OnceLock<Regex> = OnceLock::new();
static STAMP_SPLIT_REGEX: OnceLock<Regex> = OnceLock::new();
static ANY_STAMP_REGEX: OnceLock<Regex> = OnceLock::new();
static WORD_TIMED_LINE_REGEX: OnceLock<Regex> = OnceLock::new();
static WORD_TAG_STRIP_REGEX: OnceLock<Regex> = OnceLock::new();
static LINE_STAMP_STRIP_REGEX: OnceLock<Regex> = OnceLock::new();
static LEADING_SPEAKER_PREFIX: OnceLock<Regex> = OnceLock::new();
static HEX_ENTITY_REGEX: OnceLock<Regex> = OnceLock::new();
static DEC_ENTITY_REGEX: OnceLock<Regex> = OnceLock::new();

fn init_regexes() {
    LRC_STAMP_PATTERN.get_or_init(|| Regex::new(r"\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\]").unwrap());
    LRC_STAMP_INLINE.get_or_init(|| Regex::new(r"\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]").unwrap());
    LINE_REGEX.get_or_init(|| Regex::new(r"((?:\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\] ?)+)(.*)").unwrap());
    TIME_REGEX.get_or_init(|| Regex::new(r"\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\]").unwrap());
    RICH_SYNC_LINE_REGEX.get_or_init(|| Regex::new(r"\[(\d{1,2}):(\d{2})\.(\d{2,3})\](.*)").unwrap());
    RICH_SYNC_WORD_REGEX.get_or_init(|| Regex::new(r"<(\d{1,2}):(\d{2})\.(\d{2,3})>([^<]+)").unwrap());
    PAXSENIX_AGENT_LINE_REGEX.get_or_init(|| Regex::new(r"\[(\d{1,2}):(\d{2})\.(\d{2,3})\](v\d+):\s*(.*)").unwrap());
    PAXSENIX_BG_LINE_REGEX.get_or_init(|| Regex::new(r"^\[bg:\s*(.*)\]$").unwrap());
    AGENT_REGEX.get_or_init(|| Regex::new(r"\{agent:([^}]+)\}").unwrap());
    BACKGROUND_REGEX.get_or_init(|| Regex::new(r"^\{bg\}").unwrap());
    STAMP_SPLIT_REGEX.get_or_init(|| Regex::new(r"(?<=[^\n\]])\s*(\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\])").unwrap());
    ANY_STAMP_REGEX.get_or_init(|| Regex::new(r"\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]").unwrap());
    WORD_TIMED_LINE_REGEX.get_or_init(|| Regex::new(r"<\d{1,2}:\d{2}\.\d{2,3}>").unwrap());
    WORD_TAG_STRIP_REGEX.get_or_init(|| Regex::new(r"<\d{1,2}:\d{2}\.\d{2,3}>\s*").unwrap());
    LINE_STAMP_STRIP_REGEX.get_or_init(|| Regex::new(r"\[\d{1,2}:\d{2}\.\d{2,3}\]\s*").unwrap());
    LEADING_SPEAKER_PREFIX.get_or_init(|| Regex::new(r"^\s*(v\d+):\s*").unwrap());
    HEX_ENTITY_REGEX.get_or_init(|| Regex::new(r"&#x([0-9a-fA-F]+);").unwrap());
    DEC_ENTITY_REGEX.get_or_init(|| Regex::new(r"&#(\d+);").unwrap());
}

// ============================================================================
// HTML Entity Decoding
// ============================================================================

fn decode_html_entities(text: &str) -> String {
    if !text.contains('&') {
        return text.to_string();
    }
    
    let mut result = String::with_capacity(text.len());
    let mut i = 0;
    let chars: Vec<char> = text.chars().collect();
    
    while i < chars.len() {
        if chars[i] == '&' {
            if let Some(semi_pos) = text[i..].find(';') {
                let end = i + semi_pos + 1;
                if end - i < 12 {
                    let entity = &text[i..end];
                    let decoded = match entity {
                        "&apos;" => Some('\''),
                        "&quot;" => Some('"'),
                        "&lt;" => Some('<'),
                        "&gt;" => Some('>'),
                        "&nbsp;" => Some(' '),
                        "&amp;" => Some('&'),
                        _ if entity.starts_with("&#x") => {
                            let hex = &entity[3..entity.len()-1];
                            u32::from_str_radix(hex, 16).ok()
                                .and_then(std::char::from_u32)
                        }
                        _ if entity.starts_with("&#") => {
                            let dec = &entity[2..entity.len()-1];
                            dec.parse::<u32>().ok()
                                .and_then(std::char::from_u32)
                        }
                        _ => None,
                    };
                    if let Some(c) = decoded {
                        result.push(c);
                        i = end;
                        continue;
                    }
                }
            }
        }
        result.push(chars[i]);
        i += 1;
    }
    result
}

// ============================================================================
// Transliteration Maps
// ============================================================================

fn get_kana_romaji_map() -> HashMap<&'static str, &'static str> {
    let mut map = HashMap::new();
    // Digraphs
    map.extend([
        ("キャ", "kya"), ("キュ", "kyu"), ("キョ", "kyo"),
        ("シャ", "sha"), ("シュ", "shu"), ("ショ", "sho"),
        ("チャ", "cha"), ("チュ", "chu"), ("チョ", "cho"),
        ("ニャ", "nya"), ("ニュ", "nyu"), ("ニョ", "nyo"),
        ("ヒャ", "hya"), ("ヒュ", "hyu"), ("ヒョ", "hyo"),
        ("ミャ", "mya"), ("ミュ", "myu"), ("ミョ", "myo"),
        ("リャ", "rya"), ("リュ", "ryu"), ("リョ", "ryo"),
        ("ギャ", "gya"), ("ギュ", "gyu"), ("ギョ", "gyo"),
        ("ジャ", "ja"), ("ジュ", "ju"), ("ジョ", "jo"),
        ("ヂャ", "ja"), ("ヂュ", "ju"), ("ヂョ", "jo"),
        ("ビャ", "bya"), ("ビュ", "byu"), ("ビョ", "byo"),
        ("ピャ", "pya"), ("ピュ", "pyu"), ("ピョ", "pyo"),
        // Basic Katakana
        ("ア", "a"), ("イ", "i"), ("ウ", "u"), ("エ", "e"), ("オ", "o"),
        ("カ", "ka"), ("キ", "ki"), ("ク", "ku"), ("ケ", "ke"), ("コ", "ko"),
        ("サ", "sa"), ("シ", "shi"), ("ス", "su"), ("セ", "se"), ("ソ", "so"),
        ("タ", "ta"), ("チ", "chi"), ("ツ", "tsu"), ("テ", "te"), ("ト", "to"),
        ("ナ", "na"), ("ニ", "ni"), ("ヌ", "nu"), ("ネ", "ne"), ("ノ", "no"),
        ("ハ", "ha"), ("ヒ", "hi"), ("フ", "fu"), ("ヘ", "he"), ("ホ", "ho"),
        ("マ", "ma"), ("ミ", "mi"), ("ム", "mu"), ("メ", "me"), ("モ", "mo"),
        ("ヤ", "ya"), ("ユ", "yu"), ("ヨ", "yo"),
        ("ラ", "ra"), ("リ", "ri"), ("ル", "ru"), ("レ", "re"), ("ロ", "ro"),
        ("ワ", "wa"), ("ヲ", "o"), ("ン", "n"),
        // Dakuten
        ("ガ", "ga"), ("ギ", "gi"), ("グ", "gu"), ("ゲ", "ge"), ("ゴ", "go"),
        ("ザ", "za"), ("ジ", "ji"), ("ズ", "zu"), ("ゼ", "ze"), ("ゾ", "zo"),
        ("ダ", "da"), ("ヂ", "ji"), ("ヅ", "zu"), ("デ", "de"), ("ド", "do"),
        // Handakuten
        ("バ", "ba"), ("ビ", "bi"), ("ブ", "bu"), ("ベ", "be"), ("ボ", "bo"),
        ("パ", "pa"), ("ピ", "pi"), ("プ", "pu"), ("ペ", "pe"), ("ポ", "po"),
        // Chōonpu
        ("ー", ""),
    ]);
    map
}

// ============================================================================
// Main parsing logic
// ============================================================================

fn normalize_lrc_line_breaks(lyrics: &str) -> String {
    let stamps = ANY_STAMP_REGEX.get().unwrap().find_iter(lyrics).count();
    if stamps < 2 {
        return lyrics.to_string();
    }
    let newlines = lyrics.chars().filter(|&c| c == '\n').count();
    if stamps <= newlines + 1 {
        return lyrics.to_string();
    }
    
    STAMP_SPLIT_REGEX.get().unwrap()
        .replace_all(lyrics, |caps: &regex::Captures| {
            format!("\n{}", &caps[1])
        })
        .trim_start_matches('\n')
        .to_string()
}

fn parse_timestamp_to_ms(minutes: i64, seconds: i64, fraction: &str) -> i64 {
    let frac_len = fraction.len();
    let frac_val = fraction.parse::<i64>().unwrap_or(0);
    let millis_part = if frac_len == 3 { frac_val } else { frac_val * 10 };
    minutes * 60_000 + seconds * 1000 + millis_part
}

fn parse_timestamp_to_seconds(minutes: i64, seconds: i64, fraction: &str) -> f64 {
    let frac_len = fraction.len();
    let frac_val = fraction.parse::<i64>().unwrap_or(0) as f64;
    let frac_part = if frac_len == 3 { frac_val / 1000.0 } else { frac_val / 100.0 };
    minutes as f64 * 60.0 + seconds as f64 + frac_part
}

fn get_next_line_start_time(current_index: usize, lines: &[String]) -> Option<f64> {
    for i in (current_index + 1)..lines.len() {
        let line = &lines[i];
        if let Some(caps) = TIME_REGEX.get().unwrap().find(line) {
            if let (Some(m), Some(s), Some(f)) = (caps.get(1), caps.get(2), caps.get(3)) {
                return Some(parse_timestamp_to_seconds(
                    m.as_str().parse().unwrap_or(0),
                    s.as_str().parse().unwrap_or(0),
                    f.as_str(),
                ));
            }
        }
    }
    None
}

fn parse_rich_sync_words(content: &str, current_index: usize, all_lines: &[String]) -> Option<Vec<WordTimestamp>> {
    let word_matches: Vec<_> = RICH_SYNC_WORD_REGEX.get().unwrap()
        .find_iter(content)
        .collect();
    
    if word_matches.is_empty() {
        return None;
    }
    
    // Check for trailing timestamp
    let last_match_end = word_matches.last().unwrap().end();
    let trailing_content = content[last_match_end..].trim();
    
    let angle_trailing = Regex::new(r"<(\d{1,2}):(\d{2})\.(\d{2,3})>").unwrap()
        .find(trailing_content);
    let square_trailing = Regex::new(r"\[(\d{1,2}):(\d{2})\.(\d{2,3})\]").unwrap()
        .find(trailing_content);
    let trailing_match = angle_trailing.or(square_trailing);
    
    let trailing_end_time = trailing_match.and_then(|m| {
        let caps = m.as_str();
        let parts: Vec<&str> = caps[1..caps.len()-1].split([':', '.']).collect();
        if parts.len() == 3 {
            Some(parse_timestamp_to_seconds(
                parts[0].parse().unwrap_or(0),
                parts[1].parse().unwrap_or(0),
                parts[2],
            ))
        } else { None }
    });
    
    let next_line_time = get_next_line_start_time(current_index, all_lines);
    
    let mut word_timings = Vec::new();
    
    for (idx, m) in word_matches.iter().enumerate() {
        let caps = m.as_str();
        // Parse <MM:SS.mm>word
        let time_part = &caps[1..caps.find('>').unwrap()];
        let word_part = &caps[caps.find('>').unwrap()+1..];
        
        let parts: Vec<&str> = time_part.split([':', '.']).collect();
        if parts.len() != 3 { continue; }
        
        let start_time = parse_timestamp_to_seconds(
            parts[0].parse().unwrap_or(0),
            parts[1].parse().unwrap_or(0),
            parts[2],
        );
        
        let words: Vec<&str> = word_part.trim().split_whitespace().collect();
        let has_trailing_space = word_part.ends_with(' ');
        
        let next_timestamp = if idx < word_matches.len() - 1 {
            let next_m = &word_matches[idx + 1];
            let next_caps = next_m.as_str();
            let next_time_part = &next_caps[1..next_caps.find('>').unwrap()];
            let next_parts: Vec<&str> = next_time_part.split([':', '.']).collect();
            if next_parts.len() == 3 {
                parse_timestamp_to_seconds(
                    next_parts[0].parse().unwrap_or(0),
                    next_parts[1].parse().unwrap_or(0),
                    next_parts[2],
                )
            } else { start_time + 0.5 }
        } else {
            trailing_end_time.or(next_line_time).unwrap_or(start_time + 0.5)
        };
        
        for (wi, word) in words.iter().enumerate() {
            let is_last_in_group = wi == words.len() - 1;
            let is_last_overall = idx == word_matches.len() - 1 && is_last_in_group;
            
            let word_start = start_time + (next_timestamp - start_time) * wi as f64 / words.len() as f64;
            let word_end = if !is_last_in_group {
                start_time + (next_timestamp - start_time) * (wi + 1) as f64 / words.len() as f64
            } else if !is_last_overall {
                next_timestamp
            } else {
                trailing_end_time.or(next_line_time).unwrap_or(start_time + 0.5)
            };
            
            let word_has_space = if !is_last_in_group { true } else { has_trailing_space };
            
            word_timings.push(WordTimestamp {
                start_time: word_start,
                end_time: word_end,
                word: word.to_string(),
                has_trailing_space: word_has_space,
            });
        }
    }
    
    Some(word_timings)
}

fn parse_standard_lyrics(lines: &[String]) -> Vec<LyricsEntry> {
    let mut result = Vec::new();
    
    for line in lines {
        let trimmed = line.trim();
        if trimmed.is_empty() { continue; }
        
        if let Some(caps) = LINE_REGEX.get().unwrap().captures(trimmed) {
            let timestamps_str = &caps[1];
            let text = caps[2].trim().to_string();
            if text.is_empty() { continue; }
            
            // Parse all timestamps
            for time_match in TIME_REGEX.get().unwrap().find_iter(timestamps_str) {
                let time_caps = TIME_REGEX.get().unwrap().captures(time_match.as_str()).unwrap();
                let minutes = time_caps.get(1).unwrap().as_str().parse().unwrap_or(0);
                let seconds = time_caps.get(2).unwrap().as_str().parse().unwrap_or(0);
                let fraction = time_caps.get(3).map(|m| m.as_str()).unwrap_or("0");
                
                let time_ms = parse_timestamp_to_ms(minutes, seconds, fraction);
                result.push(LyricsEntry::new(time_ms, text.clone()));
            }
        }
    }
    
    result.sort_by_key(|e| e.time);
    result
}

fn parse_rich_sync_lyrics(lines: &[String]) -> Vec<LyricsEntry> {
    let mut result = Vec::new();
    let mut last_non_bg_agent: Option<String> = None;
    
    for (idx, line) in lines.iter().enumerate() {
        let trimmed = line.trim();
        
        // Try Paxsenix bg format
        if let Some(caps) = PAXSENIX_BG_LINE_REGEX.get().unwrap().captures(trimmed) {
            let content = caps.get(1).unwrap().as_str();
            let word_timings = parse_rich_sync_words(content, idx, lines);
            let plain_text = WORD_TAG_STRIP_REGEX.get().unwrap()
                .replace_all(content, "").trim().to_string();
            let line_time = word_timings.as_ref().and_then(|w| w.first())
                .map(|wt| (wt.start_time * 1000.0) as i64).unwrap_or(0);
            
            result.push(LyricsEntry {
                time: line_time,
                text: plain_text,
                words: word_timings,
                agent: last_non_bg_agent.clone().or(Some("bg".to_string())),
                is_background: true,
            });
            continue;
        }
        
        // Try Paxsenix agent format
        if let Some(caps) = PAXSENIX_AGENT_LINE_REGEX.get().unwrap().captures(trimmed) {
            let minutes = caps.get(1).unwrap().as_str().parse().unwrap_or(0);
            let seconds = caps.get(2).unwrap().as_str().parse().unwrap_or(0);
            let fraction = caps.get(3).unwrap().as_str();
            let agent = caps.get(4).unwrap().as_str().to_string();
            let content = caps.get(5).unwrap().as_str();
            
            let millis_part = if fraction.len() == 3 { fraction.parse::<i64>().unwrap_or(0) } else { fraction.parse::<i64>().unwrap_or(0) * 10 };
            let line_time = minutes * 60_000 + seconds * 1_000 + millis_part;
            
            let word_timings = parse_rich_sync_words(content, idx, lines);
            let plain_text = WORD_TAG_STRIP_REGEX.get().unwrap()
                .replace_all(content, "").trim().to_string();
            
            last_non_bg_agent = Some(agent.clone());
            result.push(LyricsEntry {
                time: line_time,
                text: plain_text,
                words: word_timings,
                agent: Some(agent),
                is_background: false,
            });
            continue;
        }
        
        // Try existing rich sync format
        if let Some(caps) = RICH_SYNC_LINE_REGEX.get().unwrap().captures(trimmed) {
            let minutes = caps.get(1).unwrap().as_str().parse().unwrap_or(0);
            let seconds = caps.get(2).unwrap().as_str().parse().unwrap_or(0);
            let fraction = caps.get(3).unwrap().as_str();
            let mut content = caps.get(4).unwrap().as_str().trim_start().to_string();
            
            let millis_part = if fraction.len() == 3 { fraction.parse::<i64>().unwrap_or(0) } else { fraction.parse::<i64>().unwrap_or(0) * 10 };
            let line_time = minutes * 60_000 + seconds * 1_000 + millis_part;
            
            // Parse agent
            let agent = AGENT_REGEX.get().unwrap()
                .captures(&content)
                .and_then(|c| c.get(1).map(|m| m.as_str().to_string()));
            if agent.is_some() {
                content = AGENT_REGEX.get().unwrap().replace(&content, "").to_string();
            }
            
            // Parse background
            let is_background = BACKGROUND_REGEX.get().unwrap().is_match(&content);
            if is_background {
                content = BACKGROUND_REGEX.get().unwrap().replace(&content, "").to_string();
            }
            
            let word_timings = parse_rich_sync_words(&content, idx, lines);
            let plain_text = WORD_TAG_STRIP_REGEX.get().unwrap()
                .replace_all(&content, "").trim().to_string();
            
            if !is_background {
                if let Some(ref a) = agent { last_non_bg_agent = Some(a.clone()); }
            }
            
            result.push(LyricsEntry {
                time: line_time,
                text: plain_text,
                words: word_timings,
                agent: if is_background { last_non_bg_agent.clone().or(Some("bg".to_string())) } else { agent },
                is_background,
            });
        }
    }
    
    result.sort_by_key(|e| e.time);
    result
}

fn parse_word_timed_lyrics(lines: &[String]) -> Vec<LyricsEntry> {
    let mut result = Vec::new();
    
    for (idx, line) in lines.iter().enumerate() {
        let trimmed = line.trim();
        if trimmed.is_empty() { continue; }
        
        if let Some(word_timings) = parse_rich_sync_words(trimmed, idx, lines) {
            let first = word_timings.iter().min_by(|a, b| a.start_time.total_cmp(&b.start_time));
            if let Some(first_wt) = first {
                let text = WORD_TAG_STRIP_REGEX.get().unwrap()
                    .replace_all(trimmed, "")
                    .replace(LINE_STAMP_STRIP_REGEX.get().unwrap().as_str(), "")
                    .trim().to_string();
                
                if !text.is_empty() {
                    result.push(LyricsEntry {
                        time: (first_wt.start_time * 1000.0) as i64,
                        text,
                        words: Some(word_timings),
                        agent: None,
                        is_background: false,
                    });
                }
            }
        } else if let Some(entries) = parse_line(trimmed) {
            result.extend(entries);
        }
    }
    
    result.sort_by_key(|e| e.time);
    collapse_consecutive_duplicates(result)
}

fn parse_line(line: &str) -> Option<Vec<LyricsEntry>> {
    // Simplified - delegate to standard parser
    let lines = vec![line.to_string()];
    Some(parse_standard_lyrics(&lines))
}

fn collapse_consecutive_duplicates(entries: Vec<LyricsEntry>) -> Vec<LyricsEntry> {
    if entries.len() < 2 { return entries; }
    
    let mut result = Vec::with_capacity(entries.len());
    let mut prev_text: Option<String> = None;
    let mut prev_bg = false;
    
    for entry in entries {
        let text = entry.text.trim().to_string();
        let repeats = !text.is_empty() 
            && prev_text.as_ref().map(|p| p.eq_ignore_ascii_case(&text)).unwrap_or(false)
            && entry.is_background == prev_bg;
        
        if !repeats {
            result.push(entry);
            prev_text = Some(text);
            prev_bg = entry.is_background;
        }
    }
    result
}

fn strip_speaker_prefixes(entries: Vec<LyricsEntry>) -> Vec<LyricsEntry> {
    entries.into_iter().map(|mut entry| {
        if let Some(m) = LEADING_SPEAKER_PREFIX.get().unwrap().find(&entry.text) {
            entry.text = entry.text[m.end()..].to_string();
            entry.agent = entry.agent.or(Some(m.as_str().trim_end_matches(':').to_string()));
        }
        entry
    }).collect()
}

fn clean_title_for_search(title: &str) -> String {
    Regex::new(r"\s*[(\[].*?[)\]]").unwrap()
        .replace_all(title, "")
        .trim()
        .to_string()
}

fn filter_lyrics_credit_lines(lyrics: &str) -> String {
    lyrics.lines()
        .filter(|line| {
            let mut text = line.trim().to_string();
            loop {
                let prev_len = text.len();
                text = Regex::new(r"^\[\d\d:\d\d\.\d{2,3}\]").unwrap().replace(&text, "").to_string();
                text = Regex::new(r"^\{agent:[^}]+\}").unwrap().replace(&text, "").to_string();
                text = Regex::new(r"^\{bg\}").unwrap().replace(&text, "").to_string();
                text = Regex::new(r"^\[bg:.*\]").unwrap().replace(&text, "").to_string();
                text = Regex::new(r"^v\d+:").unwrap().replace(&text, "").to_string();
                text = text.trim().to_string();
                if text.len() == prev_len { break; }
            }
            let lower = text.to_lowercase();
            !(lower.starts_with("synced by") || lower.starts_with("lyrics by") 
                || lower.starts_with("music by") || lower.starts_with("arranged by")
                || (lower.starts_with('[') && lower.ends_with(']') && lower.len() < 40 && lower.contains("synced by")))
        })
        .collect::<Vec<_>>()
        .join("\n")
}

// ============================================================================
// Public API
// ============================================================================

pub fn parse_lyrics(lyrics: &str) -> Vec<LyricsEntry> {
    init_regexes();
    
    if lyrics.trim().is_empty() {
        return Vec::new();
    }
    
    // Fast unescape
    let unescaped = if lyrics.contains('\\') || lyrics.starts_with('"') {
        let s = lyrics.trim().trim_start_matches('"').trim_end_matches('"');
        let mut result = String::with_capacity(s.len());
        let mut chars = s.chars().peekable();
        while let Some(c) = chars.next() {
            if c == '\\' {
                if let Some(&next) = chars.peek() {
                    match next {
                        '\\' => { result.push('\\'); chars.next(); }
                        'n' => { result.push('\n'); chars.next(); }
                        'r' => { result.push('\r'); chars.next(); }
                        't' => { result.push('\t'); chars.next(); }
                        _ => { result.push(c); }
                    }
                } else {
                    result.push(c);
                }
            } else {
                result.push(c);
            }
        }
        result
    } else {
        lyrics.to_string()
    };
    
    let decoded = decode_html_entities(&unescaped);
    let normalized = normalize_lrc_line_breaks(&decoded);
    
    let lines: Vec<String> = normalized.lines()
        .filter(|l| !l.trim().is_empty() || l.trim().starts_with('[') || l.trim().starts_with('<'))
        .filter(|l| !l.trim().starts_with("[offset:"))
        .map(|l| l.to_string())
        .collect();
    
    if lines.is_empty() { return Vec::new(); }
    
    let is_rich_sync = lines.iter().any(|l| {
        RICH_SYNC_LINE_REGEX.get().unwrap().is_match(l.trim()) 
            && RICH_SYNC_WORD_REGEX.get().unwrap().is_match(l)
    });
    
    let is_word_timed = !is_rich_sync && lines.iter().any(|l| {
        WORD_TIMED_LINE_REGEX.get().unwrap().is_match(l)
    });
    
    let entries = if is_rich_sync {
        parse_rich_sync_lyrics(&lines)
    } else if is_word_timed {
        parse_word_timed_lyrics(&lines)
    } else {
        parse_standard_lyrics(&lines)
    };
    
    strip_speaker_prefixes(collapse_consecutive_duplicates(entries))
}

// ============================================================================
// JNI Bindings
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_lyrics_LyricsUtils_nativeParseLyrics(
    mut env: JNIEnv,
    _class: JClass,
    lyrics: JString,
) -> JString {
    let input: String = env.get_string(&lyrics).unwrap().into();
    let entries = parse_lyrics(&input);
    
    // Serialize to JSON
    let json = serde_json::to_string(&entries).unwrap_or_else(|_| "[]".to_string());
    env.new_string(json).unwrap().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_lyrics_LyricsUtils_nativeCleanTitleForSearch(
    mut env: JNIEnv,
    _class: JClass,
    title: JString,
) -> JString {
    let input: String = env.get_string(&title).unwrap().into();
    let result = clean_title_for_search(&input);
    env.new_string(result).unwrap().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_lyrics_LyricsUtils_nativeFilterLyricsCreditLines(
    mut env: JNIEnv,
    _class: JClass,
    lyrics: JString,
) -> JString {
    let input: String = env.get_string(&lyrics).unwrap().into();
    let result = filter_lyrics_credit_lines(&input);
    env.new_string(result).unwrap().into_raw()
}

// For JNI to work, we need serde_json
#[cfg(feature = "jni")]
mod json_support {
    use serde::{Serialize, Serializer};
    use super::{LyricsEntry, WordTimestamp};
    
    impl Serialize for WordTimestamp {
        fn serialize<S>(&self, serializer: S) -> Result<S::Ok, S::Error>
        where S: Serializer {
            use serde::ser::SerializeStruct;
            let mut state = serializer.serialize_struct("WordTimestamp", 4)?;
            state.serialize_field("startTime", &self.start_time)?;
            state.serialize_field("endTime", &self.end_time)?;
            state.serialize_field("word", &self.word)?;
            state.serialize_field("hasTrailingSpace", &self.has_trailing_space)?;
            state.end()
        }
    }
    
    impl Serialize for LyricsEntry {
        fn serialize<S>(&self, serializer: S) -> Result<S::Ok, S::Error>
        where S: Serializer {
            use serde::ser::SerializeStruct;
            let mut state = serializer.serialize_struct("LyricsEntry", 5)?;
            state.serialize_field("time", &self.time)?;
            state.serialize_field("text", &self.text)?;
            state.serialize_field("words", &self.words)?;
            state.serialize_field("agent", &self.agent)?;
            state.serialize_field("isBackground", &self.is_background)?;
            state.end()
        }
    }
}