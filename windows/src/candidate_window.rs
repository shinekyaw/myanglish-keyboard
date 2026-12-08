use std::cell::RefCell;
use std::rc::Rc;

use myanglish_core::{Candidate, DesktopInputMode};
use windows::core::PCWSTR;
use windows::Win32::Foundation::{COLORREF, HINSTANCE, HWND, LPARAM, LRESULT, RECT, WPARAM};
use windows::Win32::Graphics::Gdi::{
    BeginPaint, CreateFontW, CreateSolidBrush, DeleteObject, DrawTextW, EndPaint, FillRect,
    GetMonitorInfoW, MonitorFromRect, RoundRect, SelectObject, SetBkMode, SetTextColor,
    CLEARTYPE_QUALITY, CLIP_DEFAULT_PRECIS, DEFAULT_CHARSET, DEFAULT_PITCH, DT_LEFT, DT_SINGLELINE,
    DT_VCENTER, FF_SWISS, FW_BOLD, FW_NORMAL, FW_SEMIBOLD, HFONT, MONITORINFO,
    MONITOR_DEFAULTTONEAREST, OUT_DEFAULT_PRECIS, PAINTSTRUCT, TRANSPARENT,
};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::System::Registry::{RegGetValueW, HKEY_CURRENT_USER, RRF_RT_REG_DWORD};
use windows::Win32::UI::WindowsAndMessaging::{
    CreateWindowExW, DefWindowProcW, DestroyWindow, GetClientRect, GetWindowLongPtrW, LoadCursorW,
    RegisterClassW, SetWindowLongPtrW, SetWindowPos, ShowWindow, GWLP_USERDATA, HWND_TOPMOST,
    IDC_ARROW, SWP_NOACTIVATE, SWP_SHOWWINDOW, SW_HIDE, WM_ERASEBKGND, WM_LBUTTONDOWN,
    WM_MOUSEACTIVATE, WM_PAINT, WNDCLASSW, WS_EX_NOACTIVATE, WS_EX_TOOLWINDOW, WS_EX_TOPMOST,
    WS_POPUP,
};

use crate::guids::{to_wide, to_wide_null};

pub type SelectCallback = Rc<dyn Fn(u32)>;

struct PopupState {
    preedit: String,
    candidates: Vec<Candidate>,
    highlighted_index: u32,
    font_size: u32,
    mode: DesktopInputMode,
    row_rects: Vec<RECT>,
    on_select: Option<SelectCallback>,
}

impl Default for PopupState {
    fn default() -> Self {
        Self {
            preedit: String::new(),
            candidates: Vec::new(),
            highlighted_index: 0,
            font_size: 15,
            mode: DesktopInputMode::Myanglish,
            row_rects: Vec::new(),
            on_select: None,
        }
    }
}

pub struct CandidateWindow {
    hwnd: HWND,
    state: Box<RefCell<PopupState>>,
}

impl CandidateWindow {
    pub fn create(on_select: SelectCallback) -> Option<Self> {
        unsafe {
            let class_name = to_wide_null("MyanglishCandidatePopup");
            let hinst: HINSTANCE = GetModuleHandleW(None).unwrap_or_default().into();

            let wc = WNDCLASSW {
                lpfnWndProc: Some(wnd_proc),
                hInstance: hinst,
                hCursor: LoadCursorW(None, IDC_ARROW).unwrap_or_default(),
                lpszClassName: PCWSTR(class_name.as_ptr()),
                ..Default::default()
            };
            let _ = RegisterClassW(&wc);

            let hwnd = CreateWindowExW(
                WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE | WS_EX_TOPMOST,
                PCWSTR(class_name.as_ptr()),
                PCWSTR::null(),
                WS_POPUP,
                0,
                0,
                220,
                160,
                None,
                None,
                hinst,
                None,
            )
            .ok()?;

            let state = Box::new(RefCell::new(PopupState::default()));
            state.borrow_mut().on_select = Some(on_select);
            let state_ptr = &*state as *const RefCell<PopupState> as isize;
            SetWindowLongPtrW(hwnd, GWLP_USERDATA, state_ptr);

            Some(Self { hwnd, state })
        }
    }

    pub fn update(
        &self,
        preedit: &str,
        candidates: &[Candidate],
        highlighted_index: u32,
        font_size: u32,
        mode: DesktopInputMode,
        caret_rect: RECT,
    ) {
        if preedit.is_empty() || candidates.is_empty() {
            self.hide();
            return;
        }

        let row_h = ((font_size as i32) + 14).max(28);
        let header_h = 26;
        let pad_v = 8;
        let width = 260;
        let height = pad_v * 2 + header_h + (candidates.len() as i32) * row_h;

        {
            let mut st = self.state.borrow_mut();
            st.preedit = preedit.to_string();
            st.candidates = candidates.to_vec();
            st.highlighted_index = highlighted_index;
            st.font_size = font_size;
            st.mode = mode;
            st.row_rects.clear();
            let mut y = pad_v + header_h;
            for _ in 0..candidates.len() {
                st.row_rects.push(RECT {
                    left: 6,
                    top: y,
                    right: width - 6,
                    bottom: y + row_h - 2,
                });
                y += row_h;
            }
        }

        let (x, y) = compute_origin(caret_rect, width, height);
        unsafe {
            let _ = SetWindowPos(
                self.hwnd,
                HWND_TOPMOST,
                x,
                y,
                width,
                height,
                SWP_NOACTIVATE | SWP_SHOWWINDOW,
            );
            let _ = windows::Win32::Graphics::Gdi::InvalidateRect(self.hwnd, None, true);
        }
    }

    pub fn hide(&self) {
        unsafe {
            let _ = ShowWindow(self.hwnd, SW_HIDE);
        }
    }
}

impl Drop for CandidateWindow {
    fn drop(&mut self) {
        unsafe {
            SetWindowLongPtrW(self.hwnd, GWLP_USERDATA, 0);
            let _ = DestroyWindow(self.hwnd);
        }
    }
}

fn compute_origin(caret_rect: RECT, width: i32, height: i32) -> (i32, i32) {
    unsafe {
        let hmon = MonitorFromRect(&caret_rect, MONITOR_DEFAULTTONEAREST);
        let mut mi = MONITORINFO {
            cbSize: std::mem::size_of::<MONITORINFO>() as u32,
            ..Default::default()
        };
        let work = if GetMonitorInfoW(hmon, &mut mi).as_bool() {
            mi.rcWork
        } else {
            RECT {
                left: 0,
                top: 0,
                right: 1920,
                bottom: 1080,
            }
        };

        let mut x = caret_rect.left;
        let mut y = caret_rect.bottom + 6;
        if y + height > work.bottom {
            y = caret_rect.top - height - 6;
        }
        if y < work.top {
            y = work.top + 4;
        }
        if x + width > work.right {
            x = work.right - width - 4;
        }
        if x < work.left {
            x = work.left + 4;
        }
        (x, y)
    }
}

fn is_dark_theme() -> bool {
    unsafe {
        let subkey = to_wide_null("Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize");
        let val = to_wide_null("AppsUseLightTheme");
        let mut data: u32 = 1;
        let mut size = std::mem::size_of::<u32>() as u32;
        let status = RegGetValueW(
            HKEY_CURRENT_USER,
            PCWSTR(subkey.as_ptr()),
            PCWSTR(val.as_ptr()),
            RRF_RT_REG_DWORD,
            None,
            Some(&mut data as *mut u32 as *mut core::ffi::c_void),
            Some(&mut size),
        );
        if status.is_ok() {
            data == 0
        } else {
            false
        }
    }
}

unsafe extern "system" fn wnd_proc(
    hwnd: HWND,
    msg: u32,
    wparam: WPARAM,
    lparam: LPARAM,
) -> LRESULT {
    const MA_NOACTIVATE: isize = 3;

    match msg {
        WM_MOUSEACTIVATE => LRESULT(MA_NOACTIVATE),
        WM_ERASEBKGND => LRESULT(1),
        WM_LBUTTONDOWN => {
            let ptr = GetWindowLongPtrW(hwnd, GWLP_USERDATA) as *const RefCell<PopupState>;
            if !ptr.is_null() {
                let x = (lparam.0 & 0xffff) as i16 as i32;
                let y = ((lparam.0 >> 16) & 0xffff) as i16 as i32;
                let st = (*ptr).borrow();
                for (i, r) in st.row_rects.iter().enumerate() {
                    if x >= r.left && x <= r.right && y >= r.top && y <= r.bottom {
                        if let Some(cb) = &st.on_select {
                            cb(i as u32);
                        }
                        break;
                    }
                }
            }
            LRESULT(0)
        }
        WM_PAINT => {
            let mut ps = PAINTSTRUCT::default();
            let hdc = BeginPaint(hwnd, &mut ps);
            let mut rc = RECT::default();
            let _ = GetClientRect(hwnd, &mut rc);

            let dark = is_dark_theme();
            let bg_color = if dark { COLORREF(0x00242424) } else { COLORREF(0x00FBFBFB) };
            let border_color = if dark { COLORREF(0x00454545) } else { COLORREF(0x00D8D8D8) };
            let text_color = if dark { COLORREF(0x00F2F2F2) } else { COLORREF(0x001A1A1A) };
            let muted_color = if dark { COLORREF(0x00A0A0A0) } else { COLORREF(0x00666666) };
            let accent_color = COLORREF(0x00606A00); // RGB(0, 106, 96) in BGR

            let bg_brush = CreateSolidBrush(bg_color);
            FillRect(hdc, &rc, bg_brush);
            let _ = DeleteObject(bg_brush);

            let border_brush = CreateSolidBrush(border_color);
            let _ = RoundRect(hdc, rc.left, rc.top, rc.right, rc.bottom, 10, 10);
            let inner_rc = RECT {
                left: rc.left + 1,
                top: rc.top + 1,
                right: rc.right - 1,
                bottom: rc.bottom - 1,
            };
            let bg_brush2 = CreateSolidBrush(bg_color);
            FillRect(hdc, &inner_rc, bg_brush2);
            let _ = DeleteObject(bg_brush2);
            let _ = DeleteObject(border_brush);

            SetBkMode(hdc, TRANSPARENT);

            let ptr = GetWindowLongPtrW(hwnd, GWLP_USERDATA) as *const RefCell<PopupState>;
            if !ptr.is_null() {
                let st = (*ptr).borrow();

                let ui_font_name = to_wide_null("Segoe UI");
                let mm_font_name = to_wide_null("Myanmar Text");
                let header_font = make_font(&ui_font_name, 14, FW_SEMIBOLD.0 as i32);
                let num_font = make_font(&ui_font_name, 13, FW_BOLD.0 as i32);
                let cand_font = make_font(&mm_font_name, (st.font_size as i32) + 4, FW_NORMAL.0 as i32);
                let en_font = make_font(&ui_font_name, (st.font_size as i32) + 2, FW_NORMAL.0 as i32);

                let old_font = SelectObject(hdc, header_font);
                SetTextColor(hdc, muted_color);
                let mut hdr_rc = RECT {
                    left: 10,
                    top: 6,
                    right: rc.right - 40,
                    bottom: 26,
                };
                let mut hdr_w = to_wide(&st.preedit);
                DrawTextW(hdc, &mut hdr_w, &mut hdr_rc, DT_LEFT | DT_VCENTER | DT_SINGLELINE);

                SetTextColor(hdc, accent_color);
                let mut mode_rc = RECT {
                    left: rc.right - 38,
                    top: 6,
                    right: rc.right - 10,
                    bottom: 26,
                };
                let mode_str = if st.mode == DesktopInputMode::English { "EN" } else { "MY" };
                let mut mode_w = to_wide(mode_str);
                DrawTextW(hdc, &mut mode_w, &mut mode_rc, DT_LEFT | DT_VCENTER | DT_SINGLELINE);

                let accent_brush = CreateSolidBrush(accent_color);
                for (idx, cand) in st.candidates.iter().enumerate() {
                    let Some(row_rc) = st.row_rects.get(idx) else {
                        break;
                    };
                    let is_hi = idx == st.highlighted_index as usize;
                    if is_hi {
                        FillRect(hdc, row_rc, accent_brush);
                    }

                    SelectObject(hdc, num_font);
                    SetTextColor(hdc, if is_hi { COLORREF(0x00FFFFFF) } else { muted_color });
                    let mut num_rc = RECT {
                        left: row_rc.left + 8,
                        top: row_rc.top,
                        right: row_rc.left + 28,
                        bottom: row_rc.bottom,
                    };
                    let mut num_w = to_wide(&format!("{}.", idx + 1));
                    DrawTextW(hdc, &mut num_w, &mut num_rc, DT_LEFT | DT_VCENTER | DT_SINGLELINE);

                    SelectObject(hdc, if cand.is_english { en_font } else { cand_font });
                    SetTextColor(hdc, if is_hi { COLORREF(0x00FFFFFF) } else { text_color });
                    let mut txt_rc = RECT {
                        left: row_rc.left + 30,
                        top: row_rc.top,
                        right: row_rc.right - 8,
                        bottom: row_rc.bottom,
                    };
                    let mut txt_w = to_wide(&cand.text);
                    DrawTextW(hdc, &mut txt_w, &mut txt_rc, DT_LEFT | DT_VCENTER | DT_SINGLELINE);
                }
                let _ = DeleteObject(accent_brush);

                SelectObject(hdc, old_font);
                let _ = DeleteObject(header_font);
                let _ = DeleteObject(num_font);
                let _ = DeleteObject(cand_font);
                let _ = DeleteObject(en_font);
            }

            let _ = EndPaint(hwnd, &ps);
            LRESULT(0)
        }
        _ => DefWindowProcW(hwnd, msg, wparam, lparam),
    }
}

unsafe fn make_font(face: &[u16], height: i32, weight: i32) -> HFONT {
    CreateFontW(
        -height,
        0,
        0,
        0,
        weight,
        0,
        0,
        0,
        DEFAULT_CHARSET.0 as u32,
        OUT_DEFAULT_PRECIS.0 as u32,
        CLIP_DEFAULT_PRECIS.0 as u32,
        CLEARTYPE_QUALITY.0 as u32,
        (DEFAULT_PITCH.0 | FF_SWISS.0) as u32,
        PCWSTR(face.as_ptr()),
    )
}
