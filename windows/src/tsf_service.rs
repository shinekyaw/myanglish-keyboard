use std::cell::RefCell;
use std::mem::ManuallyDrop;
use std::rc::Rc;
use std::sync::Arc;

use myanglish_core::{DesktopAction, DesktopKey, DesktopSession};
use windows::core::{implement, ComObject, Interface, Result, GUID};
use windows::Win32::Foundation::{BOOL, LPARAM, RECT, WPARAM};
use windows::Win32::UI::Input::KeyboardAndMouse::{
    GetKeyboardState, GetKeyState, ToUnicode, VK_BACK, VK_CAPITAL, VK_CONTROL, VK_DOWN, VK_ESCAPE,
    VK_LEFT, VK_LSHIFT, VK_LWIN, VK_MENU, VK_RETURN, VK_RIGHT, VK_RSHIFT, VK_RWIN, VK_SHIFT,
    VK_SPACE, VK_TAB, VK_UP,
};
use windows::Win32::UI::TextServices::{
    ITfComposition, ITfCompositionSink, ITfCompositionSink_Impl, ITfContext, ITfContextComposition,
    ITfDocumentMgr, ITfEditSession, ITfEditSession_Impl, ITfInsertAtSelection, ITfKeyEventSink,
    ITfKeyEventSink_Impl, ITfKeystrokeMgr, ITfLangBarItemMgr, ITfSource,
    ITfTextInputProcessor, ITfTextInputProcessorEx, ITfTextInputProcessorEx_Impl,
    ITfTextInputProcessor_Impl, ITfThreadMgr, ITfThreadMgrEventSink, ITfThreadMgrEventSink_Impl,
    TfAnchor, TF_AE_NONE, TF_ANCHOR_END, TF_DEFAULT_SELECTION, TF_ES_ASYNCDONTCARE, TF_ES_READ,
    TF_ES_READWRITE, TF_ES_SYNC, TF_IAS_NOQUERY, TF_INVALID_COOKIE, TF_SELECTION,
    TF_SELECTIONSTYLE,
};

use crate::candidate_window::CandidateWindow;
use crate::guids::{storage_dir, to_wide};
use crate::langbar::MyanglishLangBarButton;

struct InnerState {
    thread_mgr: Option<ITfThreadMgr>,
    client_id: u32,
    thread_mgr_sink_cookie: u32,
    composition: Option<ITfComposition>,
    langbar_btn: Option<ComObject<MyanglishLangBarButton>>,
    candidate_win: Option<CandidateWindow>,
    pending_action: Option<DesktopAction>,
    active_context: Option<ITfContext>,
}

impl Default for InnerState {
    fn default() -> Self {
        Self {
            thread_mgr: None,
            client_id: 0,
            thread_mgr_sink_cookie: TF_INVALID_COOKIE,
            composition: None,
            langbar_btn: None,
            candidate_win: None,
            pending_action: None,
            active_context: None,
        }
    }
}

#[implement(
    ITfTextInputProcessor,
    ITfTextInputProcessorEx,
    ITfThreadMgrEventSink,
    ITfKeyEventSink,
    ITfCompositionSink
)]
pub struct MyanglishTextService {
    session: Arc<DesktopSession>,
    state: Rc<RefCell<InnerState>>,
}

impl MyanglishTextService {
    pub fn new() -> Self {
        Self {
            session: Arc::new(DesktopSession::new(storage_dir())),
            state: Rc::new(RefCell::new(InnerState::default())),
        }
    }

    fn activate_internal(&self, ptim: Option<&ITfThreadMgr>, tid: u32) -> Result<()> {
        let Some(thread_mgr) = ptim else {
            return Err(windows::core::Error::from_win32());
        };

        {
            let mut st = self.state.borrow_mut();
            st.thread_mgr = Some(thread_mgr.clone());
            st.client_id = tid;

            unsafe {
                let source: ITfSource = thread_mgr.cast()?;
                let sink: windows::core::IUnknown = self.cast()?;
                st.thread_mgr_sink_cookie = source.AdviseSink(&ITfThreadMgrEventSink::IID, &sink)?;

                let key_mgr: ITfKeystrokeMgr = thread_mgr.cast()?;
                let key_sink: ITfKeyEventSink = self.cast()?;
                key_mgr.AdviseKeyEventSink(tid, &key_sink, BOOL(1))?;
            }
        }

        // Create candidate window on the UI thread
        let session_for_click = Arc::clone(&self.session);
        let state_for_click = Rc::clone(&self.state);
        let comp_sink: ITfCompositionSink = unsafe { self.cast()? };
        let candidate_win = CandidateWindow::create(Rc::new(move |idx| {
            let action = session_for_click.select_candidate(idx);
            let ctx = state_for_click.borrow().active_context.clone();
            if let Some(context) = ctx {
                let _ = request_apply_action(
                    tid,
                    &context,
                    action,
                    Rc::clone(&state_for_click),
                    comp_sink.clone(),
                    session_for_click.config().font_size,
                );
            }
        }));
        self.state.borrow_mut().candidate_win = candidate_win;

        // Register Language Bar MY/EN button
        let session_for_bar = Arc::clone(&self.session);
        let state_for_bar = Rc::clone(&self.state);
        let btn = ComObject::new(MyanglishLangBarButton::new(
            session_for_bar,
            Box::new(move || {
                if let Some(cw) = &state_for_bar.borrow().candidate_win {
                    cw.hide();
                }
            }),
        ));
        if let Ok(lb_mgr) = thread_mgr.cast::<ITfLangBarItemMgr>() {
            unsafe {
                let _ = lb_mgr.AddItem(&btn.to_interface::<windows::Win32::UI::TextServices::ITfLangBarItem>());
            }
        }
        self.state.borrow_mut().langbar_btn = Some(btn);

        Ok(())
    }

    fn handle_key_test_or_down(&self, pic: Option<&ITfContext>, wparam: WPARAM, _lparam: LPARAM, execute: bool) -> BOOL {
        let vk = (wparam.0 & 0xff) as u16;
        let ctrl = is_vk_down(VK_CONTROL.0);
        let alt = is_vk_down(VK_MENU.0);
        let shift = is_vk_down(VK_SHIFT.0);
        let meta = is_vk_down(VK_LWIN.0) || is_vk_down(VK_RWIN.0);

        if vk == VK_SHIFT.0 || vk == VK_LSHIFT.0 || vk == VK_RSHIFT.0 {
            if execute {
                let action = self.session.handle_modifier_state(true, ctrl || alt || meta, false);
                self.dispatch_action(pic, action);
            }
            return BOOL(0);
        }

        if vk == VK_CAPITAL.0 {
            if !execute {
                let action = self.session.handle_modifier_state(shift, ctrl || alt || meta, true);
                let handled = action.handled;
                if handled {
                    self.state.borrow_mut().pending_action = Some(action);
                }
                return BOOL(if handled { 1 } else { 0 });
            } else {
                let pending = self.state.borrow_mut().pending_action.take();
                let action = pending.unwrap_or_else(|| {
                    self.session.handle_modifier_state(shift, ctrl || alt || meta, true)
                });
                let handled = action.handled;
                self.dispatch_action(pic, action);
                return BOOL(if handled { 1 } else { 0 });
            }
        }

        if !execute {
            let Some((key, ch)) = map_vk_to_desktop_key(vk) else {
                return BOOL(0);
            };
            let has_comp = self.state.borrow().composition.is_some();
            let tid = self.state.borrow().client_id;
            let before = if key == DesktopKey::Backspace && !has_comp {
                pic.and_then(|ctx| read_before_cursor(tid, ctx))
            } else {
                None
            };
            let action = self.session.handle_key(key, ch, shift, ctrl, alt, meta, before);
            let handled = action.handled;
            if handled {
                self.state.borrow_mut().pending_action = Some(action);
            } else if action.mode_changed {
                self.notify_langbar();
            }
            return BOOL(if handled { 1 } else { 0 });
        }

        let pending = self.state.borrow_mut().pending_action.take();
        let action = match pending {
            Some(a) => a,
            None => {
                let Some((key, ch)) = map_vk_to_desktop_key(vk) else {
                    return BOOL(0);
                };
                let has_comp = self.state.borrow().composition.is_some();
                let tid = self.state.borrow().client_id;
                let before = if key == DesktopKey::Backspace && !has_comp {
                    pic.and_then(|ctx| read_before_cursor(tid, ctx))
                } else {
                    None
                };
                self.session.handle_key(key, ch, shift, ctrl, alt, meta, before)
            }
        };

        let handled = action.handled;
        self.dispatch_action(pic, action);
        BOOL(if handled { 1 } else { 0 })
    }

    fn dispatch_action(&self, pic: Option<&ITfContext>, action: DesktopAction) {
        if action.mode_changed {
            self.notify_langbar();
        }

        if let Some(ctx) = pic {
            let tid = {
                let mut st = self.state.borrow_mut();
                st.active_context = Some(ctx.clone());
                st.client_id
            };
            let font_size = self.session.config().font_size;
            if let Ok(comp_sink) = unsafe { self.cast::<ITfCompositionSink>() } {
                let _ = request_apply_action(tid, ctx, action, Rc::clone(&self.state), comp_sink, font_size);
            }
        } else if action.preedit_text.is_empty() {
            if let Some(cw) = &self.state.borrow().candidate_win {
                cw.hide();
            }
        }
    }

    fn notify_langbar(&self) {
        if let Some(btn) = &self.state.borrow().langbar_btn {
            btn.notify_update();
        }
    }
}

impl ITfTextInputProcessor_Impl for MyanglishTextService_Impl {
    fn Activate(&self, ptim: Option<&ITfThreadMgr>, tid: u32) -> Result<()> {
        self.activate_internal(ptim, tid)
    }

    fn Deactivate(&self) -> Result<()> {
        let mut st = self.state.borrow_mut();
        if let Some(cw) = &st.candidate_win {
            cw.hide();
        }
        st.candidate_win = None;
        st.composition = None;
        st.active_context = None;
        st.pending_action = None;

        if let Some(tm) = st.thread_mgr.take() {
            unsafe {
                if let Some(btn) = st.langbar_btn.take() {
                    if let Ok(lb_mgr) = tm.cast::<ITfLangBarItemMgr>() {
                        let _ = lb_mgr.RemoveItem(&btn.to_interface::<windows::Win32::UI::TextServices::ITfLangBarItem>());
                    }
                }
                if let Ok(key_mgr) = tm.cast::<ITfKeystrokeMgr>() {
                    let _ = key_mgr.UnadviseKeyEventSink(st.client_id);
                }
                if st.thread_mgr_sink_cookie != TF_INVALID_COOKIE {
                    if let Ok(source) = tm.cast::<ITfSource>() {
                        let _ = source.UnadviseSink(st.thread_mgr_sink_cookie);
                    }
                    st.thread_mgr_sink_cookie = TF_INVALID_COOKIE;
                }
            }
        }
        self.session.reset();
        Ok(())
    }
}

impl ITfTextInputProcessorEx_Impl for MyanglishTextService_Impl {
    fn ActivateEx(&self, ptim: Option<&ITfThreadMgr>, tid: u32, _dwflags: u32) -> Result<()> {
        self.activate_internal(ptim, tid)
    }
}

impl ITfThreadMgrEventSink_Impl for MyanglishTextService_Impl {
    fn OnInitDocumentMgr(&self, _pdim: Option<&ITfDocumentMgr>) -> Result<()> {
        Ok(())
    }

    fn OnUninitDocumentMgr(&self, _pdim: Option<&ITfDocumentMgr>) -> Result<()> {
        Ok(())
    }

    fn OnSetFocus(&self, pdimfocus: Option<&ITfDocumentMgr>, _pdimprevfocus: Option<&ITfDocumentMgr>) -> Result<()> {
        let _ = self.session.reload_config();
        let top_ctx = pdimfocus.and_then(|d| unsafe { d.GetTop().ok() });
        let mut st = self.state.borrow_mut();
        st.active_context = top_ctx;
        if let Some(cw) = &st.candidate_win {
            cw.hide();
        }
        Ok(())
    }

    fn OnPushContext(&self, _pic: Option<&ITfContext>) -> Result<()> {
        Ok(())
    }

    fn OnPopContext(&self, _pic: Option<&ITfContext>) -> Result<()> {
        Ok(())
    }
}

impl ITfKeyEventSink_Impl for MyanglishTextService_Impl {
    fn OnSetFocus(&self, fforeground: BOOL) -> Result<()> {
        if !fforeground.as_bool() {
            let mut st = self.state.borrow_mut();
            if let Some(cw) = &st.candidate_win {
                cw.hide();
            }
            st.pending_action = None;
        }
        Ok(())
    }

    fn OnTestKeyDown(&self, pic: Option<&ITfContext>, wparam: WPARAM, lparam: LPARAM) -> Result<BOOL> {
        Ok(self.handle_key_test_or_down(pic, wparam, lparam, false))
    }

    fn OnKeyDown(&self, pic: Option<&ITfContext>, wparam: WPARAM, lparam: LPARAM) -> Result<BOOL> {
        Ok(self.handle_key_test_or_down(pic, wparam, lparam, true))
    }

    fn OnTestKeyUp(&self, _pic: Option<&ITfContext>, wparam: WPARAM, _lparam: LPARAM) -> Result<BOOL> {
        let vk = (wparam.0 & 0xff) as u16;
        if vk == VK_SHIFT.0 || vk == VK_LSHIFT.0 || vk == VK_RSHIFT.0 {
            let ctrl = is_vk_down(VK_CONTROL.0);
            let alt = is_vk_down(VK_MENU.0);
            let meta = is_vk_down(VK_LWIN.0) || is_vk_down(VK_RWIN.0);
            let action = self.session.handle_modifier_state(false, ctrl || alt || meta, false);
            if action.mode_changed || !action.commit_text.is_empty() {
                self.dispatch_action(_pic, action);
            }
        }
        Ok(BOOL(0))
    }

    fn OnKeyUp(&self, _pic: Option<&ITfContext>, _wparam: WPARAM, _lparam: LPARAM) -> Result<BOOL> {
        Ok(BOOL(0))
    }

    fn OnPreservedKey(&self, _pic: Option<&ITfContext>, _rguid: *const GUID) -> Result<BOOL> {
        Ok(BOOL(0))
    }
}

impl ITfCompositionSink_Impl for MyanglishTextService_Impl {
    fn OnCompositionTerminated(&self, _ecwrite: u32, _pcomposition: Option<&ITfComposition>) -> Result<()> {
        let mut st = self.state.borrow_mut();
        st.composition = None;
        if let Some(cw) = &st.candidate_win {
            cw.hide();
        }
        self.session.reset();
        Ok(())
    }
}

#[implement(ITfEditSession)]
struct ApplyActionEditSession {
    context: ITfContext,
    action: DesktopAction,
    state: Rc<RefCell<InnerState>>,
    comp_sink: ITfCompositionSink,
    font_size: u32,
}

impl ITfEditSession_Impl for ApplyActionEditSession_Impl {
    fn DoEditSession(&self, ec: u32) -> Result<()> {
        unsafe {
            // 1. Smart Undo-Commit: delete N UTF-16 code units before cursor
            if self.action.delete_before_cursor_utf16 > 0 {
                let mut sel = [TF_SELECTION::default()];
                let mut fetched = 0u32;
                if self.context.GetSelection(ec, TF_DEFAULT_SELECTION, &mut sel, &mut fetched).is_ok()
                    && fetched > 0
                {
                    if let Some(range) = sel[0].range.as_ref() {
                        let clone = range.Clone()?;
                        let _ = clone.Collapse(ec, TF_ANCHOR_END)?;
                        let mut shifted = 0i32;
                        let _ = clone.ShiftStart(
                            ec,
                            -(self.action.delete_before_cursor_utf16 as i32),
                            &mut shifted,
                            std::ptr::null(),
                        );
                        let _ = clone.SetText(ec, 0, &[]);
                        let _ = clone.Collapse(ec, TF_ANCHOR_END);
                        let new_sel = [TF_SELECTION {
                            range: ManuallyDrop::new(Some(clone)),
                            style: sel[0].style,
                        }];
                        let _ = self.context.SetSelection(ec, &new_sel);
                    }
                }
            }

            // 2. Commit text if present
            if !self.action.commit_text.is_empty() {
                let wcommit = to_wide(&self.action.commit_text);
                let existing_comp = self.state.borrow_mut().composition.take();
                if let Some(comp) = existing_comp {
                    if let Ok(range) = comp.GetRange() {
                        let _ = range.SetText(ec, 0, &wcommit);
                        let _ = range.Collapse(ec, TF_ANCHOR_END);
                        let sel = [TF_SELECTION {
                            range: ManuallyDrop::new(Some(range)),
                            style: TF_SELECTIONSTYLE {
                                ase: TF_AE_NONE,
                                fInterimChar: BOOL(0),
                            },
                        }];
                        let _ = self.context.SetSelection(ec, &sel);
                    }
                    let _ = comp.EndComposition(ec);
                } else if let Ok(insert) = self.context.cast::<ITfInsertAtSelection>() {
                    if let Ok(range) = insert.InsertTextAtSelection(ec, TF_IAS_NOQUERY, &wcommit) {
                        let _ = range.Collapse(ec, TF_ANCHOR_END);
                        let sel = [TF_SELECTION {
                            range: ManuallyDrop::new(Some(range)),
                            style: TF_SELECTIONSTYLE {
                                ase: TF_AE_NONE,
                                fInterimChar: BOOL(0),
                            },
                        }];
                        let _ = self.context.SetSelection(ec, &sel);
                    }
                }
            }

            // 3. Preedit composition & candidate popup
            if !self.action.preedit_text.is_empty() {
                let wpre = to_wide(&self.action.preedit_text);
                let existing = self.state.borrow().composition.clone();
                let comp = match existing {
                    Some(c) => c,
                    None => {
                        let insert: ITfInsertAtSelection = self.context.cast()?;
                        let sel_range = insert.InsertTextAtSelection(ec, TF_IAS_NOQUERY, &[])?;
                        let ctx_comp: ITfContextComposition = self.context.cast()?;
                        let new_comp = ctx_comp.StartComposition(ec, &sel_range, &self.comp_sink)?;
                        self.state.borrow_mut().composition = Some(new_comp.clone());
                        new_comp
                    }
                };

                let range = comp.GetRange()?;
                range.SetText(ec, 0, &wpre)?;
                let caret_range = range.Clone()?;
                caret_range.Collapse(ec, TF_ANCHOR_END)?;
                let sel = [TF_SELECTION {
                    range: ManuallyDrop::new(Some(caret_range)),
                    style: TF_SELECTIONSTYLE {
                        ase: TF_AE_NONE,
                        fInterimChar: BOOL(0),
                    },
                }];
                let _ = self.context.SetSelection(ec, &sel);

                let mut caret_rect = RECT::default();
                let mut clipped = BOOL(0);
                if let Ok(view) = self.context.GetActiveView() {
                    let _ = view.GetTextExt(ec, &range, &mut caret_rect, &mut clipped);
                }

                if let Some(cw) = &self.state.borrow().candidate_win {
                    cw.update(
                        &self.action.preedit_text,
                        &self.action.candidates,
                        self.action.highlighted_index,
                        self.font_size,
                        self.action.mode,
                        caret_rect,
                    );
                }
            } else {
                let existing_comp = self.state.borrow_mut().composition.take();
                if let Some(comp) = existing_comp {
                    if let Ok(range) = comp.GetRange() {
                        let _ = range.SetText(ec, 0, &[]);
                    }
                    let _ = comp.EndComposition(ec);
                }
                if let Some(cw) = &self.state.borrow().candidate_win {
                    cw.hide();
                }
            }
        }
        Ok(())
    }
}

#[implement(ITfEditSession)]
struct ReadBeforeCursorEditSession {
    context: ITfContext,
    result: Arc<RefCell<Option<String>>>,
}

impl ITfEditSession_Impl for ReadBeforeCursorEditSession_Impl {
    fn DoEditSession(&self, ec: u32) -> Result<()> {
        unsafe {
            let mut sel = [TF_SELECTION::default()];
            let mut fetched = 0u32;
            if self.context.GetSelection(ec, TF_DEFAULT_SELECTION, &mut sel, &mut fetched).is_ok()
                && fetched > 0
            {
                if let Some(range) = sel[0].range.as_ref() {
                    let clone = range.Clone()?;
                    let _ = clone.Collapse(ec, TfAnchor(0)); // TF_ANCHOR_START
                    let mut shifted = 0i32;
                    let _ = clone.ShiftStart(ec, -32, &mut shifted, std::ptr::null());
                    let mut buf = [0u16; 64];
                    let mut len = 0u32;
                    if clone.GetText(ec, 0, &mut buf, &mut len).is_ok() && len > 0 {
                        let text = String::from_utf16_lossy(&buf[..len as usize]);
                        *self.result.borrow_mut() = Some(text);
                    }
                }
            }
        }
        Ok(())
    }
}

fn request_apply_action(
    tid: u32,
    context: &ITfContext,
    action: DesktopAction,
    state: Rc<RefCell<InnerState>>,
    comp_sink: ITfCompositionSink,
    font_size: u32,
) -> Result<()> {
    let session_obj: ITfEditSession = ApplyActionEditSession {
        context: context.clone(),
        action,
        state,
        comp_sink,
        font_size,
    }
    .into();
    unsafe {
        let _ = context.RequestEditSession(tid, &session_obj, TF_ES_ASYNCDONTCARE | TF_ES_READWRITE)?;
    }
    Ok(())
}

fn read_before_cursor(tid: u32, context: &ITfContext) -> Option<String> {
    let result = Arc::new(RefCell::new(None));
    let es: ITfEditSession = ReadBeforeCursorEditSession {
        context: context.clone(),
        result: Arc::clone(&result),
    }
    .into();
    unsafe {
        if context.RequestEditSession(tid, &es, TF_ES_SYNC | TF_ES_READ).is_ok() {
            return result.borrow_mut().take();
        }
    }
    None
}

fn is_vk_down(vk: u16) -> bool {
    unsafe { (GetKeyState(vk as i32) as u16 & 0x8000) != 0 }
}

fn map_vk_to_desktop_key(vk: u16) -> Option<(DesktopKey, String)> {
    if vk == VK_SPACE.0 {
        return Some((DesktopKey::Space, String::new()));
    }
    if vk == VK_RETURN.0 {
        return Some((DesktopKey::Enter, String::new()));
    }
    if vk == VK_BACK.0 {
        return Some((DesktopKey::Backspace, String::new()));
    }
    if vk == VK_ESCAPE.0 {
        return Some((DesktopKey::Escape, String::new()));
    }
    if vk == VK_UP.0 {
        return Some((DesktopKey::ArrowUp, String::new()));
    }
    if vk == VK_DOWN.0 {
        return Some((DesktopKey::ArrowDown, String::new()));
    }
    if vk == VK_LEFT.0 {
        return Some((DesktopKey::ArrowLeft, String::new()));
    }
    if vk == VK_RIGHT.0 {
        return Some((DesktopKey::ArrowRight, String::new()));
    }
    if vk == VK_TAB.0 {
        return Some((DesktopKey::Tab, String::new()));
    }

    let mut kb_state = [0u8; 256];
    let mut out_buf = [0u16; 8];
    unsafe {
        if GetKeyboardState(&mut kb_state).is_ok() {
            // Clear Ctrl/Alt bits so ToUnicode produces the base printable character
            kb_state[VK_CONTROL.0 as usize] = 0;
            kb_state[VK_MENU.0 as usize] = 0;
            let count = ToUnicode(vk as u32, 0, Some(&kb_state), &mut out_buf, 0);
            if count > 0 {
                let s = String::from_utf16_lossy(&out_buf[..count as usize]);
                if !s.is_empty() && s.chars().all(|c| !c.is_control()) {
                    return Some((DesktopKey::Char, s));
                }
            }
        }
    }
    None
}
