#ifndef MYANGLISH_DESKTOP_H
#define MYANGLISH_DESKTOP_H

#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct DesktopSession MyanglishDesktopSession;

enum {
    MYANGLISH_MODE_MYANGLISH = 0,
    MYANGLISH_MODE_ENGLISH = 1
};

enum {
    MYANGLISH_SHORTCUT_SHIFT_TAP = 0,
    MYANGLISH_SHORTCUT_CTRL_SHIFT_SPACE = 1,
    MYANGLISH_SHORTCUT_CAPS_LOCK_TAP = 2,
    MYANGLISH_SHORTCUT_NONE = 3
};

enum {
    MYANGLISH_KEY_CHAR = 0,
    MYANGLISH_KEY_SPACE = 1,
    MYANGLISH_KEY_ENTER = 2,
    MYANGLISH_KEY_BACKSPACE = 3,
    MYANGLISH_KEY_ESCAPE = 4,
    MYANGLISH_KEY_ARROW_UP = 5,
    MYANGLISH_KEY_ARROW_DOWN = 6,
    MYANGLISH_KEY_ARROW_LEFT = 7,
    MYANGLISH_KEY_ARROW_RIGHT = 8,
    MYANGLISH_KEY_TAB = 9
};

typedef struct {
    char *text;
    bool is_english;
    int64_t score;
} MyanglishCandidateC;

typedef struct {
    bool handled;
    uint32_t delete_before_cursor_utf16;
    uint32_t delete_before_cursor_chars;
    char *commit_text;
    char *preedit_text;
    MyanglishCandidateC *candidates;
    uint32_t candidate_count;
    uint32_t highlighted_index;
    int32_t mode;
    bool mode_changed;
} MyanglishActionC;

typedef struct {
    uint32_t max_candidates;
    bool smart_join;
    bool smart_undo_commit;
    bool myanmar_punctuation;
    int32_t toggle_shortcut;
    uint32_t font_size;
} MyanglishConfigC;

MyanglishDesktopSession *myanglish_session_new(const char *storage_dir);
void myanglish_session_free(MyanglishDesktopSession *session);

int32_t myanglish_session_mode(const MyanglishDesktopSession *session);
MyanglishConfigC myanglish_session_get_config(const MyanglishDesktopSession *session);
void myanglish_session_update_config(const MyanglishDesktopSession *session, MyanglishConfigC cfg);
MyanglishConfigC myanglish_session_reload_config(const MyanglishDesktopSession *session);
void myanglish_session_clear_personal(const MyanglishDesktopSession *session);

MyanglishActionC *myanglish_session_set_mode(const MyanglishDesktopSession *session, int32_t mode);
MyanglishActionC *myanglish_session_toggle_mode(const MyanglishDesktopSession *session);
void myanglish_session_reset(const MyanglishDesktopSession *session);
MyanglishActionC *myanglish_session_commit_and_reset(const MyanglishDesktopSession *session);
MyanglishActionC *myanglish_session_select_candidate(const MyanglishDesktopSession *session, uint32_t index);
MyanglishActionC *myanglish_session_handle_modifier(
    const MyanglishDesktopSession *session,
    bool shift_down,
    bool other_mods_down,
    bool caps_lock_toggled
);
MyanglishActionC *myanglish_session_handle_key(
    const MyanglishDesktopSession *session,
    int32_t key,
    const char *ch,
    bool shift,
    bool ctrl,
    bool alt,
    bool meta,
    const char *text_before_cursor
);

void myanglish_action_free(MyanglishActionC *action);

#ifdef __cplusplus
}
#endif

#endif /* MYANGLISH_DESKTOP_H */
