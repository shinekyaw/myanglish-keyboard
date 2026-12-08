use std::cell::RefCell;
use std::rc::Rc;
use std::sync::{Arc, Mutex};

use myanglish_core::{DesktopInputMode, DesktopSession};
use windows::core::{implement, BSTR, Interface, Result};
use windows::Win32::Foundation::{BOOL, POINT, RECT};
use windows::Win32::UI::TextServices::{
    ITfLangBarItem, ITfLangBarItemButton, ITfLangBarItemButton_Impl, ITfLangBarItemSink,
    ITfLangBarItem_Impl, ITfMenu, ITfSource, ITfSource_Impl, TfLBIClick, TF_LANGBARITEMINFO,
    TF_LBI_STATUS, TF_LBI_STYLE_BTN_BUTTON, TF_LBI_STYLE_SHOWNINTRAY, TF_LBI_TEXT,
    TF_LBI_TOOLTIP,
};
use windows::Win32::UI::WindowsAndMessaging::{
    LoadIconW, HICON, IDI_APPLICATION,
};

use crate::guids::{CLSID_MYANGLISH_TSF, GUID_MYANGLISH_LANGBAR_ITEM};
use crate::settings_dialog::open_settings_window;

const MENU_TOGGLE_MODE: u32 = 1;
const MENU_SETTINGS: u32 = 2;
const MENU_CLEAR_DICT: u32 = 3;

#[implement(ITfLangBarItem, ITfLangBarItemButton, ITfSource)]
pub struct MyanglishLangBarButton {
    session: Arc<DesktopSession>,
    sink: Mutex<Option<ITfLangBarItemSink>>,
    on_mode_toggled: Rc<RefCell<Box<dyn Fn()>>>,
}

impl MyanglishLangBarButton {
    pub fn new(session: Arc<DesktopSession>, on_mode_toggled: Box<dyn Fn()>) -> Self {
        Self {
            session,
            sink: Mutex::new(None),
            on_mode_toggled: Rc::new(RefCell::new(on_mode_toggled)),
        }
    }

    pub fn notify_update(&self) {
        if let Some(sink) = self.sink.lock().unwrap().as_ref() {
            unsafe {
                let _ = sink.OnUpdate(TF_LBI_TEXT | TF_LBI_TOOLTIP | TF_LBI_STATUS);
            }
        }
    }
}

impl ITfLangBarItem_Impl for MyanglishLangBarButton_Impl {
    fn GetInfo(&self, pinfo: *mut TF_LANGBARITEMINFO) -> Result<()> {
        if pinfo.is_null() {
            return Ok(());
        }
        unsafe {
            let info = &mut *pinfo;
            info.clsidService = CLSID_MYANGLISH_TSF;
            info.guidItem = GUID_MYANGLISH_LANGBAR_ITEM;
            info.dwStyle = TF_LBI_STYLE_BTN_BUTTON | TF_LBI_STYLE_SHOWNINTRAY;
            info.ulSort = 0;
            let desc = "Myanglish Mode";
            for (dst, src) in info.szDescription.iter_mut().zip(desc.encode_utf16()) {
                *dst = src;
            }
        }
        Ok(())
    }

    fn GetStatus(&self) -> Result<u32> {
        Ok(0)
    }

    fn Show(&self, _fshow: BOOL) -> Result<()> {
        Ok(())
    }

    fn GetTooltipString(&self) -> Result<BSTR> {
        let tip = match self.session.mode() {
            DesktopInputMode::Myanglish => "Myanglish (MY) — Click to toggle, Right-click for Settings",
            DesktopInputMode::English => "English Pass-Through (EN) — Click to toggle",
        };
        Ok(BSTR::from(tip))
    }
}

impl ITfLangBarItemButton_Impl for MyanglishLangBarButton_Impl {
    fn OnClick(&self, click: TfLBIClick, _pt: &POINT, _prcarea: *const RECT) -> Result<()> {
        if click == windows::Win32::UI::TextServices::TF_LBI_CLK_LEFT {
            let _ = self.session.toggle_mode();
            (self.on_mode_toggled.borrow())();
            self.notify_update();
        }
        Ok(())
    }

    fn InitMenu(&self, pmenu: Option<&ITfMenu>) -> Result<()> {
        let Some(menu) = pmenu else {
            return Ok(());
        };
        unsafe {
            let toggle_text: Vec<u16> = match self.session.mode() {
                DesktopInputMode::Myanglish => "Switch to English (EN)",
                DesktopInputMode::English => "Switch to Myanglish (MY)",
            }
            .encode_utf16()
            .collect();
            let _ = menu.AddMenuItem(MENU_TOGGLE_MODE, 0, None, None, &toggle_text, std::ptr::null_mut());
            let _ = menu.AddMenuItem(0, windows::Win32::UI::TextServices::TF_LBMENUF_SEPARATOR, None, None, &[], std::ptr::null_mut());
            let settings_text: Vec<u16> = "Settings…".encode_utf16().collect();
            let _ = menu.AddMenuItem(MENU_SETTINGS, 0, None, None, &settings_text, std::ptr::null_mut());
            let clear_text: Vec<u16> = "Clear Personal Dictionary".encode_utf16().collect();
            let _ = menu.AddMenuItem(MENU_CLEAR_DICT, 0, None, None, &clear_text, std::ptr::null_mut());
        }
        Ok(())
    }

    fn OnMenuSelect(&self, wid: u32) -> Result<()> {
        match wid {
            MENU_TOGGLE_MODE => {
                let _ = self.session.toggle_mode();
                (self.on_mode_toggled.borrow())();
                self.notify_update();
            }
            MENU_SETTINGS => {
                open_settings_window(Arc::clone(&self.session));
            }
            MENU_CLEAR_DICT => {
                self.session.clear_personal_data();
            }
            _ => {}
        }
        Ok(())
    }

    fn GetIcon(&self) -> Result<HICON> {
        unsafe { LoadIconW(None, IDI_APPLICATION) }
    }

    fn GetText(&self) -> Result<BSTR> {
        let label = match self.session.mode() {
            DesktopInputMode::Myanglish => "MY",
            DesktopInputMode::English => "EN",
        };
        Ok(BSTR::from(label))
    }
}

impl ITfSource_Impl for MyanglishLangBarButton_Impl {
    fn AdviseSink(&self, riid: *const windows::core::GUID, punk: Option<&windows::core::IUnknown>) -> Result<u32> {
        if riid.is_null() {
            return Err(windows::core::Error::from_win32());
        }
        unsafe {
            if *riid == ITfLangBarItemSink::IID {
                if let Some(unk) = punk {
                    let sink: ITfLangBarItemSink = unk.cast()?;
                    *self.sink.lock().unwrap() = Some(sink);
                    return Ok(1);
                }
            }
        }
        Err(windows::core::Error::from_hresult(windows::Win32::Foundation::E_NOINTERFACE))
    }

    fn UnadviseSink(&self, _dwcookie: u32) -> Result<()> {
        *self.sink.lock().unwrap() = None;
        Ok(())
    }
}
