mod candidate_window;
mod guids;
mod langbar;
mod settings_dialog;
mod tsf_service;

use std::sync::atomic::{AtomicI32, AtomicUsize, Ordering};

use windows::core::{implement, IUnknown, Interface, Result, GUID, HRESULT, PCWSTR};
use windows::Win32::Foundation::{
    BOOL, CLASS_E_CLASSNOTAVAILABLE, E_OUTOFMEMORY, HINSTANCE, HMODULE, S_FALSE, S_OK,
};
use windows::Win32::System::Com::{
    CoCreateInstance, IClassFactory, IClassFactory_Impl, CLSCTX_INPROC_SERVER,
};
use windows::Win32::System::LibraryLoader::GetModuleFileNameW;
use windows::Win32::System::Registry::{
    RegCloseKey, RegCreateKeyExW, RegDeleteTreeW, RegSetValueExW, HKEY, HKEY_LOCAL_MACHINE,
    KEY_WRITE, REG_OPTION_NON_VOLATILE, REG_SZ,
};
use windows::Win32::System::SystemServices::DLL_PROCESS_ATTACH;
use windows::Win32::UI::Input::KeyboardAndMouse::HKL;
use windows::Win32::UI::TextServices::{
    CLSID_TF_CategoryMgr, CLSID_TF_InputProcessorProfiles, GUID_TFCAT_TIPCAP_COMLESS,
    GUID_TFCAT_TIPCAP_INPUTMODECOMPARTMENT, GUID_TFCAT_TIPCAP_SECUREMODE,
    GUID_TFCAT_TIPCAP_UIELEMENTENABLED, GUID_TFCAT_TIP_KEYBOARD, ITfCategoryMgr,
    ITfInputProcessorProfileMgr,
};

use crate::guids::{
    to_wide, to_wide_null, CLSID_MYANGLISH_TSF, GUID_MYANGLISH_PROFILE, MYANGLISH_LANGID,
};
use crate::tsf_service::MyanglishTextService;

static DLL_HMODULE: AtomicUsize = AtomicUsize::new(0);
static DLL_LOCK_COUNT: AtomicI32 = AtomicI32::new(0);

#[implement(IClassFactory)]
struct MyanglishClassFactory;

impl IClassFactory_Impl for MyanglishClassFactory_Impl {
    fn CreateInstance(
        &self,
        punkouter: Option<&IUnknown>,
        riid: *const GUID,
        ppvobject: *mut *mut core::ffi::c_void,
    ) -> Result<()> {
        if ppvobject.is_null() {
            return Err(windows::core::Error::from_hresult(E_OUTOFMEMORY));
        }
        unsafe { *ppvobject = std::ptr::null_mut() };
        if punkouter.is_some() {
            return Err(windows::core::Error::from_hresult(
                windows::Win32::Foundation::CLASS_E_NOAGGREGATION,
            ));
        }
        let service: IUnknown = MyanglishTextService::new().into();
        unsafe { service.query(riid, ppvobject).ok() }
    }

    fn LockServer(&self, flock: BOOL) -> Result<()> {
        if flock.as_bool() {
            DLL_LOCK_COUNT.fetch_add(1, Ordering::SeqCst);
        } else {
            DLL_LOCK_COUNT.fetch_sub(1, Ordering::SeqCst);
        }
        Ok(())
    }
}

#[no_mangle]
pub extern "system" fn DllMain(
    hinst_dll: HINSTANCE,
    fdw_reason: u32,
    _lpv_reserved: *mut core::ffi::c_void,
) -> BOOL {
    if fdw_reason == DLL_PROCESS_ATTACH {
        DLL_HMODULE.store(hinst_dll.0 as usize, Ordering::SeqCst);
    }
    BOOL(1)
}

#[no_mangle]
pub unsafe extern "system" fn DllGetClassObject(
    rclsid: *const GUID,
    riid: *const GUID,
    ppv: *mut *mut core::ffi::c_void,
) -> HRESULT {
    if ppv.is_null() {
        return E_OUTOFMEMORY;
    }
    *ppv = std::ptr::null_mut();
    if rclsid.is_null() || *rclsid != CLSID_MYANGLISH_TSF {
        return CLASS_E_CLASSNOTAVAILABLE;
    }
    let factory: IUnknown = MyanglishClassFactory.into();
    factory.query(riid, ppv)
}

#[no_mangle]
pub extern "system" fn DllCanUnloadNow() -> HRESULT {
    if DLL_LOCK_COUNT.load(Ordering::SeqCst) <= 0 {
        S_OK
    } else {
        S_FALSE
    }
}

#[no_mangle]
pub unsafe extern "system" fn DllRegisterServer() -> HRESULT {
    match register_server_inner() {
        Ok(()) => S_OK,
        Err(e) => e.code(),
    }
}

#[no_mangle]
pub unsafe extern "system" fn DllUnregisterServer() -> HRESULT {
    match unregister_server_inner() {
        Ok(()) => S_OK,
        Err(e) => e.code(),
    }
}

fn guid_to_braced_string(g: &GUID) -> String {
    format!(
        "{{{:08X}-{:04X}-{:04X}-{:02X}{:02X}-{:02X}{:02X}{:02X}{:02X}{:02X}{:02X}}}",
        g.data1,
        g.data2,
        g.data3,
        g.data4[0],
        g.data4[1],
        g.data4[2],
        g.data4[3],
        g.data4[4],
        g.data4[5],
        g.data4[6],
        g.data4[7],
    )
}

fn current_dll_path() -> Result<String> {
    let hmod = HMODULE(DLL_HMODULE.load(Ordering::SeqCst) as *mut core::ffi::c_void);
    let mut buf = [0u16; 1024];
    let len = unsafe { GetModuleFileNameW(hmod, &mut buf) };
    if len == 0 {
        return Err(windows::core::Error::from_win32());
    }
    Ok(String::from_utf16_lossy(&buf[..len as usize]))
}

fn reg_set_sz(subkey: &str, name: Option<&str>, value: &str) -> Result<()> {
    unsafe {
        let subkey_w = to_wide_null(subkey);
        let mut hkey = HKEY::default();
        RegCreateKeyExW(
            HKEY_LOCAL_MACHINE,
            PCWSTR(subkey_w.as_ptr()),
            0,
            PCWSTR::null(),
            REG_OPTION_NON_VOLATILE,
            KEY_WRITE,
            None,
            &mut hkey,
            None,
        )
        .ok()?;
        let val_w = to_wide_null(value);
        let bytes = std::slice::from_raw_parts(val_w.as_ptr() as *const u8, val_w.len() * 2);
        let name_w = name.map(to_wide_null);
        let name_ptr = name_w.as_ref().map_or(PCWSTR::null(), |v| PCWSTR(v.as_ptr()));
        let res = RegSetValueExW(hkey, name_ptr, 0, REG_SZ, Some(bytes)).ok();
        let _ = RegCloseKey(hkey);
        res
    }
}

unsafe fn register_server_inner() -> Result<()> {
    let dll_path = current_dll_path()?;
    let clsid_str = guid_to_braced_string(&CLSID_MYANGLISH_TSF);
    let base_key = format!("Software\\Classes\\CLSID\\{clsid_str}");
    let inproc_key = format!("{base_key}\\InprocServer32");

    reg_set_sz(&base_key, None, "Myanglish Keyboard")?;
    reg_set_sz(&inproc_key, None, &dll_path)?;
    reg_set_sz(&inproc_key, Some("ThreadingModel"), "Apartment")?;

    let profile_mgr: ITfInputProcessorProfileMgr =
        CoCreateInstance(&CLSID_TF_InputProcessorProfiles, None, CLSCTX_INPROC_SERVER)?;
    let desc = to_wide("Myanglish");
    let icon = to_wide(&dll_path);
    profile_mgr.RegisterProfile(
        &CLSID_MYANGLISH_TSF,
        MYANGLISH_LANGID,
        &GUID_MYANGLISH_PROFILE,
        &desc,
        &icon,
        0,
        HKL::default(),
        0,
        BOOL(1),
        0,
    )?;

    let cat_mgr: ITfCategoryMgr =
        CoCreateInstance(&CLSID_TF_CategoryMgr, None, CLSCTX_INPROC_SERVER)?;
    for cat in [
        GUID_TFCAT_TIP_KEYBOARD,
        GUID_TFCAT_TIPCAP_SECUREMODE,
        GUID_TFCAT_TIPCAP_UIELEMENTENABLED,
        GUID_TFCAT_TIPCAP_COMLESS,
        GUID_TFCAT_TIPCAP_INPUTMODECOMPARTMENT,
    ] {
        cat_mgr.RegisterCategory(&CLSID_MYANGLISH_TSF, &cat, &CLSID_MYANGLISH_TSF)?;
    }

    Ok(())
}

unsafe fn unregister_server_inner() -> Result<()> {
    if let Ok(cat_mgr) =
        CoCreateInstance::<_, ITfCategoryMgr>(&CLSID_TF_CategoryMgr, None, CLSCTX_INPROC_SERVER)
    {
        for cat in [
            GUID_TFCAT_TIP_KEYBOARD,
            GUID_TFCAT_TIPCAP_SECUREMODE,
            GUID_TFCAT_TIPCAP_UIELEMENTENABLED,
            GUID_TFCAT_TIPCAP_COMLESS,
            GUID_TFCAT_TIPCAP_INPUTMODECOMPARTMENT,
        ] {
            let _ = cat_mgr.UnregisterCategory(&CLSID_MYANGLISH_TSF, &cat, &CLSID_MYANGLISH_TSF);
        }
    }

    if let Ok(profile_mgr) = CoCreateInstance::<_, ITfInputProcessorProfileMgr>(
        &CLSID_TF_InputProcessorProfiles,
        None,
        CLSCTX_INPROC_SERVER,
    ) {
        let _ = profile_mgr.UnregisterProfile(
            &CLSID_MYANGLISH_TSF,
            MYANGLISH_LANGID,
            &GUID_MYANGLISH_PROFILE,
            0,
        );
    }

    let clsid_str = guid_to_braced_string(&CLSID_MYANGLISH_TSF);
    let base_key = to_wide_null(&format!("Software\\Classes\\CLSID\\{clsid_str}"));
    let _ = RegDeleteTreeW(HKEY_LOCAL_MACHINE, PCWSTR(base_key.as_ptr()));
    Ok(())
}
