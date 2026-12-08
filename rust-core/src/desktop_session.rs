use std::fs;
use std::path::PathBuf;
use std::sync::Mutex;

use crate::{Candidate, MyanglishEngine};

#[derive(uniffi::Enum, Copy, Clone, Debug, PartialEq, Eq)]
#[repr(C)]
pub enum DesktopInputMode {
    Myanglish = 0,
    English = 1,
}

#[derive(uniffi::Enum, Copy, Clone, Debug, PartialEq, Eq)]
#[repr(C)]
pub enum ToggleShortcut {
    ShiftTap = 0,
    CtrlShiftSpace = 1,
    CapsLockTap = 2,
    None = 3,
}

#[derive(uniffi::Enum, Copy, Clone, Debug, PartialEq, Eq)]
#[repr(C)]
pub enum DesktopKey {
    Char = 0,
    Space = 1,
    Enter = 2,
    Backspace = 3,
    Escape = 4,
    ArrowUp = 5,
    ArrowDown = 6,
    ArrowLeft = 7,
    ArrowRight = 8,
    Tab = 9,
}

#[derive(uniffi::Record, Clone, Debug, PartialEq, Eq)]
pub struct DesktopConfig {
    pub max_candidates: u32,
    pub smart_join: bool,
    pub smart_undo_commit: bool,
    pub myanmar_punctuation: bool,
    pub toggle_shortcut: ToggleShortcut,
    pub font_size: u32,
}

impl Default for DesktopConfig {
    fn default() -> Self {
        Self {
            max_candidates: 6,
            smart_join: true,
            smart_undo_commit: true,
            myanmar_punctuation: false,
            toggle_shortcut: ToggleShortcut::ShiftTap,
            font_size: 15,
        }
    }
}

impl DesktopConfig {
    pub fn normalized(mut self) -> Self {
        self.max_candidates = self.max_candidates.clamp(1, 9);
        self.font_size = self.font_size.clamp(11, 28);
        self
    }

    fn config_path(storage_dir: &str) -> Option<PathBuf> {
        let trimmed = storage_dir.trim();
        if trimmed.is_empty() {
            None
        } else {
            let dir = PathBuf::from(trimmed);
            let _ = fs::create_dir_all(&dir);
            Some(dir.join("desktop_config.tsv"))
        }
    }

    pub fn load(storage_dir: &str) -> Self {
        let Some(path) = Self::config_path(storage_dir) else {
            return Self::default();
        };
        let Ok(contents) = fs::read_to_string(path) else {
            return Self::default();
        };
        let mut cfg = Self::default();
        for line in contents.lines() {
            let Some((k, v)) = line.split_once('\t') else {
                continue;
            };
            let v = v.trim();
            match k.trim() {
                "max_candidates" => {
                    if let Ok(n) = v.parse::<u32>() {
                        cfg.max_candidates = n;
                    }
                }
                "smart_join" => cfg.smart_join = v == "1" || v == "true",
                "smart_undo_commit" => cfg.smart_undo_commit = v == "1" || v == "true",
                "myanmar_punctuation" => cfg.myanmar_punctuation = v == "1" || v == "true",
                "toggle_shortcut" => {
                    cfg.toggle_shortcut = match v {
                        "shift_tap" | "0" => ToggleShortcut::ShiftTap,
                        "ctrl_shift_space" | "1" => ToggleShortcut::CtrlShiftSpace,
                        "caps_lock_tap" | "2" => ToggleShortcut::CapsLockTap,
                        "none" | "3" => ToggleShortcut::None,
                        _ => cfg.toggle_shortcut,
                    };
                }
                "font_size" => {
                    if let Ok(n) = v.parse::<u32>() {
                        cfg.font_size = n;
                    }
                }
                _ => {}
            }
        }
        cfg.normalized()
    }

    pub fn save(&self, storage_dir: &str) {
        let Some(path) = Self::config_path(storage_dir) else {
            return;
        };
        let shortcut_str = match self.toggle_shortcut {
            ToggleShortcut::ShiftTap => "shift_tap",
            ToggleShortcut::CtrlShiftSpace => "ctrl_shift_space",
            ToggleShortcut::CapsLockTap => "caps_lock_tap",
            ToggleShortcut::None => "none",
        };
        let out = format!(
            "max_candidates\t{}\nsmart_join\t{}\nsmart_undo_commit\t{}\nmyanmar_punctuation\t{}\ntoggle_shortcut\t{}\nfont_size\t{}\n",
            self.max_candidates,
            if self.smart_join { 1 } else { 0 },
            if self.smart_undo_commit { 1 } else { 0 },
            if self.myanmar_punctuation { 1 } else { 0 },
            shortcut_str,
            self.font_size,
        );
        let _ = fs::write(path, out);
    }
}

#[derive(uniffi::Record, Clone, Debug, PartialEq, Eq)]
pub struct DesktopAction {
    pub handled: bool,
    pub delete_before_cursor_utf16: u32,
    pub delete_before_cursor_chars: u32,
    pub commit_text: String,
    pub preedit_text: String,
    pub candidates: Vec<Candidate>,
    pub highlighted_index: u32,
    pub mode: DesktopInputMode,
    pub mode_changed: bool,
}

#[derive(Copy, Clone, Debug, PartialEq, Eq)]
enum CommitSpacing {
    None,
    SpaceOrSmartJoin { smart_join: bool },
}

#[derive(Clone, Debug)]
struct UndoRecord {
    original_latin: String,
    committed_text: String,
    prev_context: String,
}

#[derive(Debug)]
struct SessionInner {
    mode: DesktopInputMode,
    config: DesktopConfig,
    composing_latin: String,
    candidates: Vec<Candidate>,
    highlighted_index: usize,
    last_context_word: String,
    last_undo: Option<UndoRecord>,
    shift_tap_armed: bool,
    prev_shift_down: bool,
}

#[derive(uniffi::Object)]
pub struct DesktopSession {
    storage_dir: String,
    engine: MyanglishEngine,
    inner: Mutex<SessionInner>,
}

#[uniffi::export]
impl DesktopSession {
    #[uniffi::constructor]
    pub fn new(storage_dir: String) -> Self {
        let config = DesktopConfig::load(&storage_dir);
        let engine = MyanglishEngine::new(storage_dir.clone());
        Self {
            storage_dir,
            engine,
            inner: Mutex::new(SessionInner {
                mode: DesktopInputMode::Myanglish,
                config,
                composing_latin: String::new(),
                candidates: Vec::new(),
                highlighted_index: 0,
                last_context_word: String::new(),
                last_undo: None,
                shift_tap_armed: false,
                prev_shift_down: false,
            }),
        }
    }

    pub fn mode(&self) -> DesktopInputMode {
        self.inner.lock().unwrap().mode
    }

    pub fn config(&self) -> DesktopConfig {
        self.inner.lock().unwrap().config.clone()
    }

    pub fn update_config(&self, config: DesktopConfig) {
        let normalized = config.normalized();
        normalized.save(&self.storage_dir);
        let mut inner = self.inner.lock().unwrap();
        inner.config = normalized;
        if !inner.composing_latin.is_empty() {
            self.refresh_candidates_locked(&mut inner);
        }
    }

    pub fn reload_config(&self) -> DesktopConfig {
        let loaded = DesktopConfig::load(&self.storage_dir);
        let mut inner = self.inner.lock().unwrap();
        inner.config = loaded.clone();
        if !inner.composing_latin.is_empty() {
            self.refresh_candidates_locked(&mut inner);
        }
        loaded
    }

    pub fn clear_personal_data(&self) {
        self.engine.clear_personal_data();
    }

    pub fn set_mode(&self, mode: DesktopInputMode) -> DesktopAction {
        let mut inner = self.inner.lock().unwrap();
        if inner.mode == mode {
            return self.action_snapshot(&inner, false, false);
        }
        let mut commit_text = String::new();
        if !inner.composing_latin.is_empty() {
            commit_text = self.commit_selected_locked(&mut inner, CommitSpacing::None, false);
        }
        inner.last_undo = None;
        inner.shift_tap_armed = false;
        inner.mode = mode;
        let mut action = self.action_snapshot(&inner, true, true);
        action.commit_text = commit_text;
        action
    }

    pub fn toggle_mode(&self) -> DesktopAction {
        let next = match self.mode() {
            DesktopInputMode::Myanglish => DesktopInputMode::English,
            DesktopInputMode::English => DesktopInputMode::Myanglish,
        };
        self.set_mode(next)
    }

    pub fn reset(&self) {
        let mut inner = self.inner.lock().unwrap();
        inner.composing_latin.clear();
        inner.candidates.clear();
        inner.highlighted_index = 0;
        inner.last_context_word.clear();
        inner.last_undo = None;
        inner.shift_tap_armed = false;
    }

    pub fn commit_and_reset(&self) -> DesktopAction {
        let mut inner = self.inner.lock().unwrap();
        let commit_text = if !inner.composing_latin.is_empty() {
            self.commit_selected_locked(&mut inner, CommitSpacing::None, false)
        } else {
            String::new()
        };
        inner.last_context_word.clear();
        inner.last_undo = None;
        inner.shift_tap_armed = false;
        let mut action = self.action_snapshot(&inner, !commit_text.is_empty(), false);
        action.commit_text = commit_text;
        action
    }

    pub fn select_candidate(&self, index: u32) -> DesktopAction {
        let mut inner = self.inner.lock().unwrap();
        if inner.composing_latin.is_empty() || inner.candidates.is_empty() {
            return self.action_snapshot(&inner, false, false);
        }
        let idx = index as usize;
        if idx >= inner.candidates.len() {
            return self.action_snapshot(&inner, false, false);
        }
        inner.highlighted_index = idx;
        let smart_join = inner.config.smart_join;
        let commit_text = self.commit_selected_locked(
            &mut inner,
            CommitSpacing::SpaceOrSmartJoin { smart_join },
            true,
        );
        let mut action = self.action_snapshot(&inner, true, false);
        action.commit_text = commit_text;
        action
    }

    /// Track modifier transitions (primarily for Shift-tap or CapsLock-tap mode toggle).
    pub fn handle_modifier_state(
        &self,
        shift_down: bool,
        other_modifiers_down: bool,
        caps_lock_toggled: bool,
    ) -> DesktopAction {
        let mut inner = self.inner.lock().unwrap();
        if other_modifiers_down {
            inner.shift_tap_armed = false;
            inner.prev_shift_down = shift_down;
            return self.action_snapshot(&inner, false, false);
        }

        if inner.config.toggle_shortcut == ToggleShortcut::CapsLockTap && caps_lock_toggled {
            return self.toggle_mode_locked(&mut inner);
        }

        if inner.config.toggle_shortcut == ToggleShortcut::ShiftTap {
            if shift_down && !inner.prev_shift_down {
                inner.shift_tap_armed = true;
                inner.prev_shift_down = true;
                return self.action_snapshot(&inner, false, false);
            }
            if !shift_down && inner.prev_shift_down {
                inner.prev_shift_down = false;
                if inner.shift_tap_armed {
                    inner.shift_tap_armed = false;
                    return self.toggle_mode_locked(&mut inner);
                }
            }
        }
        inner.prev_shift_down = shift_down;
        self.action_snapshot(&inner, false, false)
    }

    pub fn handle_key(
        &self,
        key: DesktopKey,
        ch: String,
        shift: bool,
        ctrl: bool,
        alt: bool,
        meta: bool,
        text_before_cursor: Option<String>,
    ) -> DesktopAction {
        let mut inner = self.inner.lock().unwrap();
        // Any non-modifier key press disarms Shift-tap.
        inner.shift_tap_armed = false;

        // Shortcut check: Ctrl+Shift+Space
        if inner.config.toggle_shortcut == ToggleShortcut::CtrlShiftSpace
            && key == DesktopKey::Space
            && ctrl
            && shift
            && !alt
            && !meta
        {
            return self.toggle_mode_locked(&mut inner);
        }

        // Let system / app shortcuts (Ctrl/Alt/Cmd/Win combos) pass through untouched.
        if ctrl || alt || meta {
            return self.action_snapshot(&inner, false, false);
        }

        if inner.mode == DesktopInputMode::English {
            return self.action_snapshot(&inner, false, false);
        }

        match key {
            DesktopKey::Char => self.handle_char_locked(&mut inner, &ch),
            DesktopKey::Space => self.handle_space_locked(&mut inner),
            DesktopKey::Enter => self.handle_enter_locked(&mut inner),
            DesktopKey::Escape => self.handle_escape_locked(&mut inner),
            DesktopKey::Backspace => self.handle_backspace_locked(&mut inner, text_before_cursor),
            DesktopKey::ArrowDown | DesktopKey::ArrowRight | DesktopKey::Tab => {
                self.move_highlight_locked(&mut inner, 1)
            }
            DesktopKey::ArrowUp | DesktopKey::ArrowLeft => {
                self.move_highlight_locked(&mut inner, -1)
            }
        }
    }
}

impl DesktopSession {
    fn toggle_mode_locked(&self, inner: &mut SessionInner) -> DesktopAction {
        let next = match inner.mode {
            DesktopInputMode::Myanglish => DesktopInputMode::English,
            DesktopInputMode::English => DesktopInputMode::Myanglish,
        };
        let mut commit_text = String::new();
        if !inner.composing_latin.is_empty() {
            commit_text = self.commit_selected_locked(inner, CommitSpacing::None, false);
        }
        inner.last_undo = None;
        inner.mode = next;
        let mut action = self.action_snapshot(inner, true, true);
        action.commit_text = commit_text;
        action
    }

    fn handle_char_locked(&self, inner: &mut SessionInner, ch: &str) -> DesktopAction {
        inner.last_undo = None;

        if ch.len() == 1 {
            let b = ch.as_bytes()[0];
            if b.is_ascii_alphabetic() {
                inner.composing_latin.push(b as char);
                self.refresh_candidates_locked(inner);
                return self.action_snapshot(inner, true, false);
            }

            if b.is_ascii_digit() && !inner.composing_latin.is_empty() {
                let digit = (b - b'0') as usize;
                let max_allowed = inner
                    .candidates
                    .len()
                    .min(inner.config.max_candidates as usize);
                if digit >= 1 && digit <= max_allowed {
                    inner.highlighted_index = digit - 1;
                    let smart_join = inner.config.smart_join;
                    let commit_text = self.commit_selected_locked(
                        inner,
                        CommitSpacing::SpaceOrSmartJoin { smart_join },
                        true,
                    );
                    let mut action = self.action_snapshot(inner, true, false);
                    action.commit_text = commit_text;
                    return action;
                }
                // Digit beyond available candidates: commit active candidate, then append literal digit.
                let mut commit_text =
                    self.commit_selected_locked(inner, CommitSpacing::None, false);
                commit_text.push(b as char);
                inner.last_context_word.clear();
                let mut action = self.action_snapshot(inner, true, false);
                action.commit_text = commit_text;
                return action;
            }
        }

        // Punctuation or non-ASCII character
        let mapped_punct = if inner.config.myanmar_punctuation {
            match ch {
                "." => Some("။"),
                "," => Some("၊"),
                _ => None,
            }
        } else {
            None
        };

        if !inner.composing_latin.is_empty() {
            let mut commit_text = self.commit_selected_locked(inner, CommitSpacing::None, false);
            commit_text.push_str(mapped_punct.unwrap_or(ch));
            inner.last_context_word.clear();
            let mut action = self.action_snapshot(inner, true, false);
            action.commit_text = commit_text;
            return action;
        }

        inner.last_context_word.clear();
        if let Some(punct) = mapped_punct {
            let mut action = self.action_snapshot(inner, true, false);
            action.commit_text = punct.to_string();
            return action;
        }

        // Literal punctuation/digit when not composing passes straight through to host app.
        self.action_snapshot(inner, false, false)
    }

    fn handle_space_locked(&self, inner: &mut SessionInner) -> DesktopAction {
        if !inner.composing_latin.is_empty() {
            let smart_join = inner.config.smart_join;
            let commit_text = self.commit_selected_locked(
                inner,
                CommitSpacing::SpaceOrSmartJoin { smart_join },
                true,
            );
            let mut action = self.action_snapshot(inner, true, false);
            action.commit_text = commit_text;
            return action;
        }
        // Second Space (or Space when not composing): pass through to host app cleanly.
        inner.last_undo = None;
        inner.last_context_word.clear();
        self.action_snapshot(inner, false, false)
    }

    fn handle_enter_locked(&self, inner: &mut SessionInner) -> DesktopAction {
        inner.last_undo = None;
        if !inner.composing_latin.is_empty() {
            let commit_text = self.commit_selected_locked(inner, CommitSpacing::None, false);
            inner.last_context_word.clear();
            let mut action = self.action_snapshot(inner, true, false);
            action.commit_text = commit_text;
            return action;
        }
        inner.last_context_word.clear();
        self.action_snapshot(inner, false, false)
    }

    fn handle_escape_locked(&self, inner: &mut SessionInner) -> DesktopAction {
        inner.last_undo = None;
        if !inner.composing_latin.is_empty() {
            inner.composing_latin.clear();
            inner.candidates.clear();
            inner.highlighted_index = 0;
            return self.action_snapshot(inner, true, false);
        }
        self.action_snapshot(inner, false, false)
    }

    fn handle_backspace_locked(
        &self,
        inner: &mut SessionInner,
        text_before_cursor: Option<String>,
    ) -> DesktopAction {
        if !inner.composing_latin.is_empty() {
            inner.last_undo = None;
            inner.composing_latin.pop();
            if inner.composing_latin.is_empty() {
                inner.candidates.clear();
                inner.highlighted_index = 0;
            } else {
                self.refresh_candidates_locked(inner);
            }
            return self.action_snapshot(inner, true, false);
        }

        if inner.config.smart_undo_commit {
            if let Some(undo) = inner.last_undo.take() {
                if let Some(before) = text_before_cursor {
                    if before.ends_with(&undo.committed_text) {
                        let utf16_len = undo.committed_text.encode_utf16().count() as u32;
                        let char_len = undo.committed_text.chars().count() as u32;
                        inner.last_context_word = undo.prev_context;
                        inner.composing_latin = undo.original_latin;
                        self.refresh_candidates_locked(inner);
                        let mut action = self.action_snapshot(inner, true, false);
                        action.delete_before_cursor_utf16 = utf16_len;
                        action.delete_before_cursor_chars = char_len;
                        return action;
                    }
                }
            }
        } else {
            inner.last_undo = None;
        }

        inner.last_context_word.clear();
        self.action_snapshot(inner, false, false)
    }

    fn move_highlight_locked(&self, inner: &mut SessionInner, delta: isize) -> DesktopAction {
        if inner.composing_latin.is_empty() || inner.candidates.is_empty() {
            return self.action_snapshot(inner, false, false);
        }
        let len = inner.candidates.len() as isize;
        let cur = inner.highlighted_index as isize;
        inner.highlighted_index = (cur + delta).rem_euclid(len) as usize;
        self.action_snapshot(inner, true, false)
    }

    fn refresh_candidates_locked(&self, inner: &mut SessionInner) {
        let mut cands = self
            .engine
            .suggest(inner.composing_latin.clone(), inner.last_context_word.clone());
        cands.truncate(inner.config.max_candidates as usize);
        inner.candidates = cands;
        inner.highlighted_index = 0;
    }

    fn commit_selected_locked(
        &self,
        inner: &mut SessionInner,
        spacing: CommitSpacing,
        enable_undo: bool,
    ) -> String {
        let raw = inner.composing_latin.clone();
        let chosen = inner
            .candidates
            .get(inner.highlighted_index)
            .cloned()
            .unwrap_or(Candidate {
                text: raw.clone(),
                is_english: true,
                score: 0,
            });

        let append_space = match spacing {
            CommitSpacing::None => false,
            CommitSpacing::SpaceOrSmartJoin { smart_join } => chosen.is_english || !smart_join,
        };
        let final_commit = if append_space {
            format!("{} ", chosen.text)
        } else {
            chosen.text.clone()
        };

        let prev_context = inner.last_context_word.clone();
        self.engine
            .record_selection(raw.clone(), chosen.text.clone(), prev_context.clone());

        if chosen.is_english {
            inner.last_context_word.clear();
        } else {
            inner.last_context_word = chosen.text.clone();
        }

        inner.last_undo = if enable_undo {
            Some(UndoRecord {
                original_latin: raw,
                committed_text: final_commit.clone(),
                prev_context,
            })
        } else {
            None
        };

        inner.composing_latin.clear();
        inner.candidates.clear();
        inner.highlighted_index = 0;

        final_commit
    }

    fn action_snapshot(
        &self,
        inner: &SessionInner,
        handled: bool,
        mode_changed: bool,
    ) -> DesktopAction {
        DesktopAction {
            handled,
            delete_before_cursor_utf16: 0,
            delete_before_cursor_chars: 0,
            commit_text: String::new(),
            preedit_text: inner.composing_latin.clone(),
            candidates: inner.candidates.clone(),
            highlighted_index: inner.highlighted_index as u32,
            mode: inner.mode,
            mode_changed,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn type_word(session: &DesktopSession, word: &str) -> DesktopAction {
        let mut last = DesktopAction {
            handled: false,
            delete_before_cursor_utf16: 0,
            delete_before_cursor_chars: 0,
            commit_text: String::new(),
            preedit_text: String::new(),
            candidates: Vec::new(),
            highlighted_index: 0,
            mode: DesktopInputMode::Myanglish,
            mode_changed: false,
        };
        for ch in word.chars() {
            last = session.handle_key(
                DesktopKey::Char,
                ch.to_string(),
                false,
                false,
                false,
                false,
                None,
            );
        }
        last
    }

    #[test]
    fn smart_join_space_and_second_space_passthrough() {
        let session = DesktopSession::new(String::new());
        let a = type_word(&session, "nay");
        assert!(a.handled);
        assert_eq!(a.preedit_text, "nay");
        assert_eq!(a.candidates[0].text, "နေ");

        // Space commits top Myanmar word without trailing space
        let commit1 = session.handle_key(DesktopKey::Space, String::new(), false, false, false, false, None);
        assert!(commit1.handled);
        assert_eq!(commit1.commit_text, "နေ");
        assert!(commit1.preedit_text.is_empty());

        // Second space passes through to OS app
        let space2 = session.handle_key(DesktopKey::Space, String::new(), false, false, false, false, None);
        assert!(!space2.handled);
    }

    #[test]
    fn english_candidate_space_appends_space() {
        let session = DesktopSession::new(String::new());
        let a = type_word(&session, "coffee");
        assert!(a.candidates[0].is_english);
        let commit = session.handle_key(DesktopKey::Space, String::new(), false, false, false, false, None);
        assert!(commit.handled);
        assert_eq!(commit.commit_text, "coffee ");
    }

    #[test]
    fn digit_selects_candidate_and_arrows_move_highlight() {
        let session = DesktopSession::new(String::new());
        let a = type_word(&session, "nay");
        assert!(a.candidates.len() >= 2);
        let second = a.candidates[1].text.clone();

        let down = session.handle_key(DesktopKey::ArrowDown, String::new(), false, false, false, false, None);
        assert!(down.handled);
        assert_eq!(down.highlighted_index, 1);

        let enter = session.handle_key(DesktopKey::Enter, String::new(), false, false, false, false, None);
        assert!(enter.handled);
        assert_eq!(enter.commit_text, second);

        // Now test digit '2' selection directly on a fresh session
        let session2 = DesktopSession::new(String::new());
        let b = type_word(&session2, "nay");
        let second2 = b.candidates[1].text.clone();
        let digit2 = session2.handle_key(DesktopKey::Char, "2".into(), false, false, false, false, None);
        assert!(digit2.handled);
        let expected = if b.candidates[1].is_english {
            format!("{second2} ")
        } else {
            second2
        };
        assert_eq!(digit2.commit_text, expected);
    }

    #[test]
    fn smart_undo_commit_restores_composing_latin() {
        let session = DesktopSession::new(String::new());
        type_word(&session, "nay");
        let commit = session.handle_key(DesktopKey::Space, String::new(), false, false, false, false, None);
        assert_eq!(commit.commit_text, "နေ");

        // Immediate Backspace with surrounding text matching committed word reverts to "nay"
        let undo = session.handle_key(
            DesktopKey::Backspace,
            String::new(),
            false,
            false,
            false,
            false,
            Some("မင်္ဂလာနေ".into()),
        );
        assert!(undo.handled);
        assert_eq!(undo.delete_before_cursor_chars, 2);
        assert_eq!(undo.delete_before_cursor_utf16, 2);
        assert_eq!(undo.preedit_text, "nay");
        assert_eq!(undo.candidates[0].text, "နေ");
    }

    #[test]
    fn escape_cancels_composing_and_shift_tap_toggles_mode() {
        let session = DesktopSession::new(String::new());
        type_word(&session, "nay");
        let esc = session.handle_key(DesktopKey::Escape, String::new(), false, false, false, false, None);
        assert!(esc.handled);
        assert!(esc.preedit_text.is_empty());
        assert!(esc.commit_text.is_empty());

        // Pure Shift press + release toggles to English
        let down = session.handle_modifier_state(true, false, false);
        assert!(!down.mode_changed);
        let up = session.handle_modifier_state(false, false, false);
        assert!(up.mode_changed);
        assert_eq!(up.mode, DesktopInputMode::English);

        // In English mode, typing passes through
        let pass = session.handle_key(DesktopKey::Char, "h".into(), false, false, false, false, None);
        assert!(!pass.handled);

        // Shift + key should NOT toggle mode on Shift release
        session.handle_modifier_state(true, false, false);
        session.handle_key(DesktopKey::Char, "H".into(), true, false, false, false, None);
        let after_shifted_char = session.handle_modifier_state(false, false, false);
        assert!(!after_shifted_char.mode_changed);
        assert_eq!(after_shifted_char.mode, DesktopInputMode::English);
    }

    #[test]
    fn punctuation_literal_by_default_and_myanmar_when_configured() {
        let session = DesktopSession::new(String::new());
        // Literal '.' when not composing passes through
        let lit = session.handle_key(DesktopKey::Char, ".".into(), false, false, false, false, None);
        assert!(!lit.handled);

        // Enable Myanmar punctuation
        let mut cfg = session.config();
        cfg.myanmar_punctuation = true;
        cfg.smart_join = false;
        session.update_config(cfg);

        type_word(&session, "nay");
        let space_no_join = session.handle_key(DesktopKey::Space, String::new(), false, false, false, false, None);
        assert_eq!(space_no_join.commit_text, "နေ ");

        let mm_dot = session.handle_key(DesktopKey::Char, ".".into(), false, false, false, false, None);
        assert!(mm_dot.handled);
        assert_eq!(mm_dot.commit_text, "။");
    }
}
