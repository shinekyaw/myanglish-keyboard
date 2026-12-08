use std::path::PathBuf;
use windows::core::GUID;

/// COM CLSID for Myanglish Windows TSF Text Service
pub const CLSID_MYANGLISH_TSF: GUID = GUID::from_u128(0x7c9a4e10_5b8c_4f91_9a1e_32d48f6e1001);

/// TSF Language Profile GUID for Myanglish (Burmese my-MM)
pub const GUID_MYANGLISH_PROFILE: GUID = GUID::from_u128(0x7c9a4e10_5b8c_4f91_9a1e_32d48f6e1002);

/// TSF Language Bar Item GUID
pub const GUID_MYANGLISH_LANGBAR_ITEM: GUID = GUID::from_u128(0x7c9a4e10_5b8c_4f91_9a1e_32d48f6e1003);

/// Myanmar (Burmese) LANGID = 0x0455 (my-MM)
pub const MYANGLISH_LANGID: u16 = 0x0455;

pub fn to_wide_null(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(std::iter::once(0)).collect()
}

pub fn to_wide(s: &str) -> Vec<u16> {
    s.encode_utf16().collect()
}

pub fn storage_dir() -> String {
    let base = std::env::var_os("APPDATA")
        .map(PathBuf::from)
        .unwrap_or_else(std::env::temp_dir);
    let dir = base.join("Myanglish");
    let _ = std::fs::create_dir_all(&dir);
    dir.to_string_lossy().into_owned()
}
