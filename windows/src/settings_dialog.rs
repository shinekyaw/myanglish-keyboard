use std::sync::Arc;

use myanglish_core::{DesktopConfig, DesktopSession, ToggleShortcut};
use windows::core::PCWSTR;
use windows::Win32::Foundation::{HINSTANCE, HWND, LPARAM, LRESULT, WPARAM};
use windows::Win32::Graphics::Gdi::{GetStockObject, DEFAULT_GUI_FONT, HBRUSH};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::WindowsAndMessaging::{
    CreateWindowExW, DefWindowProcW, DestroyWindow, GetWindowLongPtrW, LoadCursorW,
    MessageBoxW, RegisterClassW, SendMessageW, SetForegroundWindow, SetWindowLongPtrW,
    ShowWindow, BM_GETCHECK, BM_SETCHECK, BS_AUTOCHECKBOX, BS_PUSHBUTTON, CB_ADDSTRING,
    CB_GETCURSEL, CB_SETCURSEL, CBS_DROPDOWNLIST, GWLP_USERDATA, HMENU, IDC_ARROW, MB_ICONWARNING,
    MB_OKCANCEL, IDOK, SW_SHOW, WM_COMMAND, WM_DESTROY, WM_SETFONT, WNDCLASSW, WS_CAPTION,
    WS_CHILD, WS_OVERLAPPED, WS_SYSMENU, WS_TABSTOP, WS_VISIBLE,
};

use crate::guids::to_wide_null;

const ID_COMBO_SHORTCUT: usize = 101;
const ID_COMBO_MAX_CANDS: usize = 102;
const ID_COMBO_FONT_SIZE: usize = 103;
const ID_CHK_SMART_JOIN: usize = 104;
const ID_CHK_SMART_UNDO: usize = 105;
const ID_CHK_MM_PUNCT: usize = 106;
const ID_BTN_CLEAR: usize = 107;
const ID_BTN_SAVE: usize = 108;
const ID_BTN_CANCEL: usize = 109;

struct DialogState {
    session: Arc<DesktopSession>,
    combo_shortcut: HWND,
    combo_cands: HWND,
    combo_font: HWND,
    chk_join: HWND,
    chk_undo: HWND,
    chk_punct: HWND,
}

pub fn open_settings_window(session: Arc<DesktopSession>) {
    unsafe {
        let class_name = to_wide_null("MyanglishSettingsWindow");
        let title = to_wide_null("Myanglish Keyboard Settings");
        let hinst: HINSTANCE = GetModuleHandleW(None).unwrap_or_default().into();

        let wc = WNDCLASSW {
            lpfnWndProc: Some(settings_wnd_proc),
            hInstance: hinst,
            hCursor: LoadCursorW(None, IDC_ARROW).unwrap_or_default(),
            hbrBackground: HBRUSH((windows::Win32::Graphics::Gdi::COLOR_WINDOW.0 + 1) as *mut core::ffi::c_void),
            lpszClassName: PCWSTR(class_name.as_ptr()),
            ..Default::default()
        };
        let _ = RegisterClassW(&wc);

        let Ok(hwnd) = CreateWindowExW(
            Default::default(),
            PCWSTR(class_name.as_ptr()),
            PCWSTR(title.as_ptr()),
            WS_OVERLAPPED | WS_CAPTION | WS_SYSMENU | WS_VISIBLE,
            240,
            200,
            440,
            340,
            None,
            None,
            hinst,
            None,
        ) else {
            return;
        };

        let cfg = session.reload_config();
        let font = GetStockObject(DEFAULT_GUI_FONT);

        let static_cls = to_wide_null("STATIC");
        let combo_cls = to_wide_null("COMBOBOX");
        let btn_cls = to_wide_null("BUTTON");

        let mk_label = |text: &str, x: i32, y: i32, w: i32, h: i32| {
            let t = to_wide_null(text);
            if let Ok(ctl) = CreateWindowExW(
                Default::default(),
                PCWSTR(static_cls.as_ptr()),
                PCWSTR(t.as_ptr()),
                WS_CHILD | WS_VISIBLE,
                x,
                y,
                w,
                h,
                hwnd,
                None,
                hinst,
                None,
            ) {
                SendMessageW(ctl, WM_SETFONT, WPARAM(font.0 as usize), LPARAM(1));
            }
        };

        mk_label("Toggle Shortcut:", 20, 22, 130, 20);
        let combo_shortcut = CreateWindowExW(
            Default::default(),
            PCWSTR(combo_cls.as_ptr()),
            PCWSTR::null(),
            WS_CHILD | WS_VISIBLE | WS_TABSTOP | windows::Win32::UI::WindowsAndMessaging::WINDOW_STYLE(CBS_DROPDOWNLIST as u32),
            160,
            18,
            240,
            140,
            hwnd,
            HMENU(ID_COMBO_SHORTCUT as *mut core::ffi::c_void),
            hinst,
            None,
        )
        .unwrap_or_default();
        SendMessageW(combo_shortcut, WM_SETFONT, WPARAM(font.0 as usize), LPARAM(1));
        for item in [
            "Shift Tap (Recommended)",
            "Ctrl + Shift + Space",
            "Caps Lock Tap",
            "Disabled (Use Win+Space)",
        ] {
            let w = to_wide_null(item);
            SendMessageW(combo_shortcut, CB_ADDSTRING, WPARAM(0), LPARAM(w.as_ptr() as isize));
        }
        let sc_idx = match cfg.toggle_shortcut {
            ToggleShortcut::ShiftTap => 0,
            ToggleShortcut::CtrlShiftSpace => 1,
            ToggleShortcut::CapsLockTap => 2,
            ToggleShortcut::None => 3,
        };
        SendMessageW(combo_shortcut, CB_SETCURSEL, WPARAM(sc_idx), LPARAM(0));

        mk_label("Max Candidates:", 20, 56, 130, 20);
        let combo_cands = CreateWindowExW(
            Default::default(),
            PCWSTR(combo_cls.as_ptr()),
            PCWSTR::null(),
            WS_CHILD | WS_VISIBLE | WS_TABSTOP | windows::Win32::UI::WindowsAndMessaging::WINDOW_STYLE(CBS_DROPDOWNLIST as u32),
            160,
            52,
            120,
            180,
            hwnd,
            HMENU(ID_COMBO_MAX_CANDS as *mut core::ffi::c_void),
            hinst,
            None,
        )
        .unwrap_or_default();
        SendMessageW(combo_cands, WM_SETFONT, WPARAM(font.0 as usize), LPARAM(1));
        for n in 3..=9 {
            let w = to_wide_null(&format!("{n} candidates"));
            SendMessageW(combo_cands, CB_ADDSTRING, WPARAM(0), LPARAM(w.as_ptr() as isize));
        }
        SendMessageW(
            combo_cands,
            CB_SETCURSEL,
            WPARAM((cfg.max_candidates.clamp(3, 9) - 3) as usize),
            LPARAM(0),
        );

        mk_label("Font Size:", 20, 90, 130, 20);
        let combo_font = CreateWindowExW(
            Default::default(),
            PCWSTR(combo_cls.as_ptr()),
            PCWSTR::null(),
            WS_CHILD | WS_VISIBLE | WS_TABSTOP | windows::Win32::UI::WindowsAndMessaging::WINDOW_STYLE(CBS_DROPDOWNLIST as u32),
            160,
            86,
            120,
            180,
            hwnd,
            HMENU(ID_COMBO_FONT_SIZE as *mut core::ffi::c_void),
            hinst,
            None,
        )
        .unwrap_or_default();
        SendMessageW(combo_font, WM_SETFONT, WPARAM(font.0 as usize), LPARAM(1));
        for sz in [12, 14, 15, 16, 18, 20, 22] {
            let w = to_wide_null(&format!("{sz} pt"));
            SendMessageW(combo_font, CB_ADDSTRING, WPARAM(0), LPARAM(w.as_ptr() as isize));
        }
        let font_idx = [12u32, 14, 15, 16, 18, 20, 22]
            .iter()
            .position(|&s| s == cfg.font_size)
            .unwrap_or(2);
        SendMessageW(combo_font, CB_SETCURSEL, WPARAM(font_idx), LPARAM(0));

        let mk_chk = |label: &str, id: usize, y: i32, checked: bool| -> HWND {
            let w = to_wide_null(label);
            let h = CreateWindowExW(
                Default::default(),
                PCWSTR(btn_cls.as_ptr()),
                PCWSTR(w.as_ptr()),
                WS_CHILD | WS_VISIBLE | WS_TABSTOP | windows::Win32::UI::WindowsAndMessaging::WINDOW_STYLE(BS_AUTOCHECKBOX as u32),
                20,
                y,
                390,
                22,
                hwnd,
                HMENU(id as *mut core::ffi::c_void),
                hinst,
                None,
            )
            .unwrap_or_default();
            SendMessageW(h, WM_SETFONT, WPARAM(font.0 as usize), LPARAM(1));
            SendMessageW(h, BM_SETCHECK, WPARAM(if checked { 1 } else { 0 }), LPARAM(0));
            h
        };

        let chk_join = mk_chk(
            "Smart Join (Space commits Myanmar without trailing space)",
            ID_CHK_SMART_JOIN,
            126,
            cfg.smart_join,
        );
        let chk_undo = mk_chk(
            "Smart Undo-Commit (Immediate Backspace restores Myanglish)",
            ID_CHK_SMART_UNDO,
            154,
            cfg.smart_undo_commit,
        );
        let chk_punct = mk_chk(
            "Map '.' and ',' to Myanmar '။' and '၊' in Myanglish mode",
            ID_CHK_MM_PUNCT,
            182,
            cfg.myanmar_punctuation,
        );

        let mk_btn = |label: &str, id: usize, x: i32, y: i32, w: i32| {
            let t = to_wide_null(label);
            if let Ok(b) = CreateWindowExW(
                Default::default(),
                PCWSTR(btn_cls.as_ptr()),
                PCWSTR(t.as_ptr()),
                WS_CHILD | WS_VISIBLE | WS_TABSTOP | windows::Win32::UI::WindowsAndMessaging::WINDOW_STYLE(BS_PUSHBUTTON as u32),
                x,
                y,
                w,
                28,
                hwnd,
                HMENU(id as *mut core::ffi::c_void),
                hinst,
                None,
            ) {
                SendMessageW(b, WM_SETFONT, WPARAM(font.0 as usize), LPARAM(1));
            }
        };

        mk_btn("Clear Personal Dictionary", ID_BTN_CLEAR, 20, 224, 175);
        mk_btn("Save", ID_BTN_SAVE, 250, 260, 75);
        mk_btn("Cancel", ID_BTN_CANCEL, 335, 260, 75);

        let state = Box::new(DialogState {
            session,
            combo_shortcut,
            combo_cands,
            combo_font,
            chk_join,
            chk_undo,
            chk_punct,
        });
        SetWindowLongPtrW(hwnd, GWLP_USERDATA, Box::into_raw(state) as isize);

        let _ = ShowWindow(hwnd, SW_SHOW);
        let _ = SetForegroundWindow(hwnd);
    }
}

unsafe extern "system" fn settings_wnd_proc(
    hwnd: HWND,
    msg: u32,
    wparam: WPARAM,
    lparam: LPARAM,
) -> LRESULT {
    match msg {
        WM_COMMAND => {
            let id = wparam.0 & 0xffff;
            let ptr = GetWindowLongPtrW(hwnd, GWLP_USERDATA) as *mut DialogState;
            if !ptr.is_null() {
                let st = &*ptr;
                match id {
                    ID_BTN_CLEAR => {
                        let msg_w = to_wide_null("Clear locally learned Myanglish word rankings and bigrams?");
                        let cap_w = to_wide_null("Clear Personal Dictionary");
                        if MessageBoxW(hwnd, PCWSTR(msg_w.as_ptr()), PCWSTR(cap_w.as_ptr()), MB_OKCANCEL | MB_ICONWARNING) == IDOK {
                            st.session.clear_personal_data();
                        }
                    }
                    ID_BTN_SAVE => {
                        let sc_idx = SendMessageW(st.combo_shortcut, CB_GETCURSEL, WPARAM(0), LPARAM(0)).0;
                        let toggle_shortcut = match sc_idx {
                            1 => ToggleShortcut::CtrlShiftSpace,
                            2 => ToggleShortcut::CapsLockTap,
                            3 => ToggleShortcut::None,
                            _ => ToggleShortcut::ShiftTap,
                        };
                        let cand_idx = SendMessageW(st.combo_cands, CB_GETCURSEL, WPARAM(0), LPARAM(0)).0.max(0) as u32;
                        let font_idx = SendMessageW(st.combo_font, CB_GETCURSEL, WPARAM(0), LPARAM(0)).0.max(0) as usize;
                        let font_sizes = [12u32, 14, 15, 16, 18, 20, 22];
                        let font_size = *font_sizes.get(font_idx).unwrap_or(&15);

                        let cfg = DesktopConfig {
                            max_candidates: (cand_idx + 3).clamp(3, 9),
                            smart_join: SendMessageW(st.chk_join, BM_GETCHECK, WPARAM(0), LPARAM(0)).0 != 0,
                            smart_undo_commit: SendMessageW(st.chk_undo, BM_GETCHECK, WPARAM(0), LPARAM(0)).0 != 0,
                            myanmar_punctuation: SendMessageW(st.chk_punct, BM_GETCHECK, WPARAM(0), LPARAM(0)).0 != 0,
                            toggle_shortcut,
                            font_size,
                        };
                        st.session.update_config(cfg);
                        let _ = DestroyWindow(hwnd);
                    }
                    ID_BTN_CANCEL => {
                        let _ = DestroyWindow(hwnd);
                    }
                    _ => {}
                }
            }
            LRESULT(0)
        }
        WM_DESTROY => {
            let ptr = GetWindowLongPtrW(hwnd, GWLP_USERDATA) as *mut DialogState;
            if !ptr.is_null() {
                SetWindowLongPtrW(hwnd, GWLP_USERDATA, 0);
                drop(Box::from_raw(ptr));
            }
            LRESULT(0)
        }
        _ => DefWindowProcW(hwnd, msg, wparam, lparam),
    }
}
