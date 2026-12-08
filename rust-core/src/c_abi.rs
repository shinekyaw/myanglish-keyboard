use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::ptr;

use crate::desktop_session::{
    DesktopAction, DesktopConfig, DesktopInputMode, DesktopKey, DesktopSession, ToggleShortcut,
};

#[repr(C)]
pub struct MyanglishCandidateC {
    pub text: *mut c_char,
    pub is_english: bool,
    pub score: i64,
}

#[repr(C)]
pub struct MyanglishActionC {
    pub handled: bool,
    pub delete_before_cursor_utf16: u32,
    pub delete_before_cursor_chars: u32,
    pub commit_text: *mut c_char,
    pub preedit_text: *mut c_char,
    pub candidates: *mut MyanglishCandidateC,
    pub candidate_count: u32,
    pub highlighted_index: u32,
    pub mode: i32,
    pub mode_changed: bool,
}

#[repr(C)]
pub struct MyanglishConfigC {
    pub max_candidates: u32,
    pub smart_join: bool,
    pub smart_undo_commit: bool,
    pub myanmar_punctuation: bool,
    pub toggle_shortcut: i32,
    pub font_size: u32,
}

fn to_c_string(s: &str) -> *mut c_char {
    let sanitized = s.replace('\0', "");
    CString::new(sanitized)
        .unwrap_or_else(|_| CString::new("").unwrap())
        .into_raw()
}

unsafe fn from_c_str_opt(ptr: *const c_char) -> Option<String> {
    if ptr.is_null() {
        None
    } else {
        Some(CStr::from_ptr(ptr).to_string_lossy().into_owned())
    }
}

fn action_to_heap(action: DesktopAction) -> *mut MyanglishActionC {
    let count = action.candidates.len() as u32;
    let cands_ptr = if action.candidates.is_empty() {
        ptr::null_mut()
    } else {
        let mut vec: Vec<MyanglishCandidateC> = action
            .candidates
            .into_iter()
            .map(|c| MyanglishCandidateC {
                text: to_c_string(&c.text),
                is_english: c.is_english,
                score: c.score,
            })
            .collect();
        vec.shrink_to_fit();
        let ptr = vec.as_mut_ptr();
        std::mem::forget(vec);
        ptr
    };

    Box::into_raw(Box::new(MyanglishActionC {
        handled: action.handled,
        delete_before_cursor_utf16: action.delete_before_cursor_utf16,
        delete_before_cursor_chars: action.delete_before_cursor_chars,
        commit_text: to_c_string(&action.commit_text),
        preedit_text: to_c_string(&action.preedit_text),
        candidates: cands_ptr,
        candidate_count: count,
        highlighted_index: action.highlighted_index,
        mode: action.mode as i32,
        mode_changed: action.mode_changed,
    }))
}

fn cfg_to_c(cfg: DesktopConfig) -> MyanglishConfigC {
    MyanglishConfigC {
        max_candidates: cfg.max_candidates,
        smart_join: cfg.smart_join,
        smart_undo_commit: cfg.smart_undo_commit,
        myanmar_punctuation: cfg.myanmar_punctuation,
        toggle_shortcut: cfg.toggle_shortcut as i32,
        font_size: cfg.font_size,
    }
}

fn cfg_from_c(cfg: MyanglishConfigC) -> DesktopConfig {
    let shortcut = match cfg.toggle_shortcut {
        1 => ToggleShortcut::CtrlShiftSpace,
        2 => ToggleShortcut::CapsLockTap,
        3 => ToggleShortcut::None,
        _ => ToggleShortcut::ShiftTap,
    };
    DesktopConfig {
        max_candidates: cfg.max_candidates,
        smart_join: cfg.smart_join,
        smart_undo_commit: cfg.smart_undo_commit,
        myanmar_punctuation: cfg.myanmar_punctuation,
        toggle_shortcut: shortcut,
        font_size: cfg.font_size,
    }
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_new(storage_dir: *const c_char) -> *mut DesktopSession {
    let dir = from_c_str_opt(storage_dir).unwrap_or_default();
    Box::into_raw(Box::new(DesktopSession::new(dir)))
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_free(session: *mut DesktopSession) {
    if !session.is_null() {
        drop(Box::from_raw(session));
    }
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_mode(session: *const DesktopSession) -> i32 {
    if session.is_null() {
        return DesktopInputMode::Myanglish as i32;
    }
    (&*session).mode() as i32
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_get_config(
    session: *const DesktopSession,
) -> MyanglishConfigC {
    if session.is_null() {
        return cfg_to_c(DesktopConfig::default());
    }
    cfg_to_c((&*session).config())
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_update_config(
    session: *const DesktopSession,
    cfg: MyanglishConfigC,
) {
    if !session.is_null() {
        (&*session).update_config(cfg_from_c(cfg));
    }
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_reload_config(
    session: *const DesktopSession,
) -> MyanglishConfigC {
    if session.is_null() {
        return cfg_to_c(DesktopConfig::default());
    }
    cfg_to_c((&*session).reload_config())
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_clear_personal(session: *const DesktopSession) {
    if !session.is_null() {
        (&*session).clear_personal_data();
    }
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_set_mode(
    session: *const DesktopSession,
    mode: i32,
) -> *mut MyanglishActionC {
    if session.is_null() {
        return ptr::null_mut();
    }
    let m = if mode == 1 {
        DesktopInputMode::English
    } else {
        DesktopInputMode::Myanglish
    };
    action_to_heap((&*session).set_mode(m))
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_toggle_mode(
    session: *const DesktopSession,
) -> *mut MyanglishActionC {
    if session.is_null() {
        return ptr::null_mut();
    }
    action_to_heap((&*session).toggle_mode())
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_reset(session: *const DesktopSession) {
    if !session.is_null() {
        (&*session).reset();
    }
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_commit_and_reset(
    session: *const DesktopSession,
) -> *mut MyanglishActionC {
    if session.is_null() {
        return ptr::null_mut();
    }
    action_to_heap((&*session).commit_and_reset())
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_select_candidate(
    session: *const DesktopSession,
    index: u32,
) -> *mut MyanglishActionC {
    if session.is_null() {
        return ptr::null_mut();
    }
    action_to_heap((&*session).select_candidate(index))
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_handle_modifier(
    session: *const DesktopSession,
    shift_down: bool,
    other_mods_down: bool,
    caps_lock_toggled: bool,
) -> *mut MyanglishActionC {
    if session.is_null() {
        return ptr::null_mut();
    }
    action_to_heap((&*session).handle_modifier_state(
        shift_down,
        other_mods_down,
        caps_lock_toggled,
    ))
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_session_handle_key(
    session: *const DesktopSession,
    key: i32,
    ch: *const c_char,
    shift: bool,
    ctrl: bool,
    alt: bool,
    meta: bool,
    text_before_cursor: *const c_char,
) -> *mut MyanglishActionC {
    if session.is_null() {
        return ptr::null_mut();
    }
    let dk = match key {
        1 => DesktopKey::Space,
        2 => DesktopKey::Enter,
        3 => DesktopKey::Backspace,
        4 => DesktopKey::Escape,
        5 => DesktopKey::ArrowUp,
        6 => DesktopKey::ArrowDown,
        7 => DesktopKey::ArrowLeft,
        8 => DesktopKey::ArrowRight,
        9 => DesktopKey::Tab,
        _ => DesktopKey::Char,
    };
    let ch_str = from_c_str_opt(ch).unwrap_or_default();
    let before = from_c_str_opt(text_before_cursor);
    action_to_heap((&*session).handle_key(dk, ch_str, shift, ctrl, alt, meta, before))
}

#[no_mangle]
pub unsafe extern "C" fn myanglish_action_free(action: *mut MyanglishActionC) {
    if action.is_null() {
        return;
    }
    let boxed = Box::from_raw(action);
    if !boxed.commit_text.is_null() {
        drop(CString::from_raw(boxed.commit_text));
    }
    if !boxed.preedit_text.is_null() {
        drop(CString::from_raw(boxed.preedit_text));
    }
    if !boxed.candidates.is_null() && boxed.candidate_count > 0 {
        let len = boxed.candidate_count as usize;
        let vec = Vec::from_raw_parts(boxed.candidates, len, len);
        for c in vec {
            if !c.text.is_null() {
                drop(CString::from_raw(c.text));
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn c_abi_session_roundtrip() {
        unsafe {
            let empty = CString::new("").unwrap();
            let sess = myanglish_session_new(empty.as_ptr());
            assert!(!sess.is_null());

            for ch in ["n", "a", "y"] {
                let c_ch = CString::new(ch).unwrap();
                let act = myanglish_session_handle_key(
                    sess,
                    0, // Char
                    c_ch.as_ptr(),
                    false,
                    false,
                    false,
                    false,
                    ptr::null(),
                );
                assert!(!act.is_null());
                assert!((*act).handled);
                myanglish_action_free(act);
            }

            let sp = myanglish_session_handle_key(
                sess,
                1, // Space
                ptr::null(),
                false,
                false,
                false,
                false,
                ptr::null(),
            );
            assert!(!sp.is_null());
            assert!((*sp).handled);
            let committed = CStr::from_ptr((*sp).commit_text).to_string_lossy().into_owned();
            assert_eq!(committed, "နေ");
            myanglish_action_free(sp);

            myanglish_session_free(sess);
        }
    }
}
