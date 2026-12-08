#include "engine.h"
#include "myanglish_desktop.h"

#include <stdlib.h>
#include <string.h>

struct _IBusMyanglishEngine {
    IBusEngine parent;
    MyanglishDesktopSession *session;
    IBusLookupTable *table;
    IBusPropList *prop_list;
    IBusProperty *mode_prop;
    gboolean has_preedit;
};

G_DEFINE_TYPE(IBusMyanglishEngine, ibus_myanglish_engine, IBUS_TYPE_ENGINE)

static gchar *get_storage_dir(void) {
    const gchar *xdg = g_getenv("XDG_DATA_HOME");
    if (xdg && xdg[0] != '\0') {
        return g_build_filename(xdg, "myanglish", NULL);
    }
    return g_build_filename(g_get_home_dir(), ".local", "share", "myanglish", NULL);
}

static void update_mode_property(IBusMyanglishEngine *self, gint mode) {
    if (!self->mode_prop) {
        return;
    }
    const gchar *label = (mode == MYANGLISH_MODE_ENGLISH) ? "EN (English)" : "MY (Myanglish)";
    const gchar *sym = (mode == MYANGLISH_MODE_ENGLISH) ? "EN" : "MY";
    IBusText *label_text = ibus_text_new_from_string(label);
    IBusText *sym_text = ibus_text_new_from_string(sym);
    ibus_property_set_label(self->mode_prop, label_text);
    ibus_property_set_symbol(self->mode_prop, sym_text);
    ibus_engine_update_property(IBUS_ENGINE(self), self->mode_prop);
}

static void apply_action(IBusMyanglishEngine *self, MyanglishActionC *action) {
    if (!action) {
        return;
    }
    IBusEngine *engine = IBUS_ENGINE(self);

    if (action->delete_before_cursor_chars > 0) {
        ibus_engine_delete_surrounding_text(
            engine,
            -(gint)action->delete_before_cursor_chars,
            action->delete_before_cursor_chars
        );
    }

    if (action->commit_text && action->commit_text[0] != '\0') {
        if (self->has_preedit) {
            ibus_engine_hide_preedit_text(engine);
            self->has_preedit = FALSE;
        }
        IBusText *commit_txt = ibus_text_new_from_string(action->commit_text);
        ibus_engine_commit_text(engine, commit_txt);
    }

    if (action->preedit_text && action->preedit_text[0] != '\0') {
        guint char_len = (guint)g_utf8_strlen(action->preedit_text, -1);
        IBusText *preedit = ibus_text_new_from_string(action->preedit_text);
        ibus_text_append_attribute(
            preedit,
            IBUS_ATTR_TYPE_UNDERLINE,
            IBUS_ATTR_UNDERLINE_SINGLE,
            0,
            char_len
        );
        ibus_engine_update_preedit_text(engine, preedit, char_len, TRUE);
        self->has_preedit = TRUE;

        ibus_lookup_table_clear(self->table);
        MyanglishConfigC cfg = myanglish_session_get_config(self->session);
        guint page_size = cfg.max_candidates > 0 ? cfg.max_candidates : 6;
        ibus_lookup_table_set_page_size(self->table, page_size);
        ibus_lookup_table_set_orientation(self->table, IBUS_ORIENTATION_VERTICAL);

        for (guint i = 0; i < action->candidate_count; i++) {
            gchar num_buf[16];
            g_snprintf(num_buf, sizeof(num_buf), "%u.", i + 1);
            IBusText *lbl = ibus_text_new_from_string(num_buf);
            ibus_lookup_table_set_label(self->table, i, lbl);

            IBusText *cand = ibus_text_new_from_string(action->candidates[i].text);
            ibus_lookup_table_append_candidate(self->table, cand);
        }

        if (action->candidate_count > 0) {
            guint hi = action->highlighted_index < action->candidate_count ? action->highlighted_index : 0;
            ibus_lookup_table_set_cursor_pos(self->table, hi);
            ibus_engine_update_lookup_table(engine, self->table, TRUE);
        } else {
            ibus_engine_hide_lookup_table(engine);
        }
    } else {
        if (self->has_preedit) {
            ibus_engine_hide_preedit_text(engine);
            self->has_preedit = FALSE;
        }
        ibus_engine_hide_lookup_table(engine);
    }

    if (action->mode_changed) {
        update_mode_property(self, action->mode);
    }
}

static gchar *read_text_before_cursor(IBusEngine *engine, guint max_chars) {
    if (!(engine->client_capabilities & IBUS_CAP_SURROUNDING_TEXT)) {
        return NULL;
    }
    IBusText *text = NULL;
    guint cursor_pos = 0;
    guint anchor_pos = 0;
    ibus_engine_get_surrounding_text(engine, &text, &cursor_pos, &anchor_pos);
    if (!text) {
        return NULL;
    }
    const gchar *raw = ibus_text_get_text(text);
    if (!raw || cursor_pos == 0) {
        return NULL;
    }
    glong total_chars = g_utf8_strlen(raw, -1);
    if (cursor_pos > (guint)total_chars) {
        cursor_pos = (guint)total_chars;
    }
    guint start_char = cursor_pos > max_chars ? (cursor_pos - max_chars) : 0;
    const gchar *start_ptr = g_utf8_offset_to_pointer(raw, (glong)start_char);
    const gchar *end_ptr = g_utf8_offset_to_pointer(raw, (glong)cursor_pos);
    if (end_ptr <= start_ptr) {
        return NULL;
    }
    return g_strndup(start_ptr, (gsize)(end_ptr - start_ptr));
}

static gboolean ibus_myanglish_process_key_event(
    IBusEngine *engine,
    guint keyval,
    guint keycode G_GNUC_UNUSED,
    guint state
) {
    IBusMyanglishEngine *self = IBUS_MYANGLISH_ENGINE(engine);
    gboolean is_release = (state & IBUS_RELEASE_MASK) != 0;
    gboolean shift = (state & IBUS_SHIFT_MASK) != 0;
    gboolean ctrl = (state & IBUS_CONTROL_MASK) != 0;
    gboolean alt = (state & IBUS_MOD1_MASK) != 0;
    gboolean meta = (state & (IBUS_SUPER_MASK | IBUS_META_MASK)) != 0;
    gboolean other_mods = ctrl || alt || meta;

    if (keyval == IBUS_KEY_Shift_L || keyval == IBUS_KEY_Shift_R) {
        gboolean shift_down = !is_release;
        MyanglishActionC *action = myanglish_session_handle_modifier(
            self->session,
            shift_down,
            other_mods,
            FALSE
        );
        apply_action(self, action);
        myanglish_action_free(action);
        return FALSE;
    }

    if (keyval == IBUS_KEY_Caps_Lock && !is_release) {
        MyanglishActionC *action = myanglish_session_handle_modifier(
            self->session,
            shift,
            other_mods,
            TRUE
        );
        gboolean handled = action && action->handled;
        apply_action(self, action);
        myanglish_action_free(action);
        return handled;
    }

    if (is_release) {
        return FALSE;
    }

    gint mapped_key = MYANGLISH_KEY_CHAR;
    gchar utf8_buf[8] = {0};
    const gchar *ch_ptr = NULL;

    switch (keyval) {
        case IBUS_KEY_space:
        case IBUS_KEY_KP_Space:
            mapped_key = MYANGLISH_KEY_SPACE;
            break;
        case IBUS_KEY_Return:
        case IBUS_KEY_KP_Enter:
        case IBUS_KEY_ISO_Enter:
            mapped_key = MYANGLISH_KEY_ENTER;
            break;
        case IBUS_KEY_BackSpace:
            mapped_key = MYANGLISH_KEY_BACKSPACE;
            break;
        case IBUS_KEY_Escape:
            mapped_key = MYANGLISH_KEY_ESCAPE;
            break;
        case IBUS_KEY_Up:
        case IBUS_KEY_KP_Up:
            mapped_key = MYANGLISH_KEY_ARROW_UP;
            break;
        case IBUS_KEY_Down:
        case IBUS_KEY_KP_Down:
            mapped_key = MYANGLISH_KEY_ARROW_DOWN;
            break;
        case IBUS_KEY_Left:
        case IBUS_KEY_KP_Left:
            mapped_key = MYANGLISH_KEY_ARROW_LEFT;
            break;
        case IBUS_KEY_Right:
        case IBUS_KEY_KP_Right:
            mapped_key = MYANGLISH_KEY_ARROW_RIGHT;
            break;
        case IBUS_KEY_Tab:
        case IBUS_KEY_ISO_Left_Tab:
            mapped_key = MYANGLISH_KEY_TAB;
            break;
        default: {
            gunichar uc = ibus_keyval_to_unicode(keyval);
            if (uc < 0x20 || uc == 0x7f) {
                return FALSE;
            }
            gint n = g_unichar_to_utf8(uc, utf8_buf);
            utf8_buf[n] = '\0';
            ch_ptr = utf8_buf;
            break;
        }
    }

    gchar *before = NULL;
    if (mapped_key == MYANGLISH_KEY_BACKSPACE && !self->has_preedit) {
        before = read_text_before_cursor(engine, 32);
    }

    MyanglishActionC *action = myanglish_session_handle_key(
        self->session,
        mapped_key,
        ch_ptr,
        shift,
        ctrl,
        alt,
        meta,
        before
    );
    g_free(before);

    gboolean handled = action && action->handled;
    apply_action(self, action);
    myanglish_action_free(action);
    return handled;
}

static void ibus_myanglish_focus_in(IBusEngine *engine) {
    IBusMyanglishEngine *self = IBUS_MYANGLISH_ENGINE(engine);
    myanglish_session_reload_config(self->session);
    ibus_engine_register_properties(engine, self->prop_list);
    update_mode_property(self, myanglish_session_mode(self->session));
    IBUS_ENGINE_CLASS(ibus_myanglish_engine_parent_class)->focus_in(engine);
}

static void ibus_myanglish_focus_out(IBusEngine *engine) {
    IBusMyanglishEngine *self = IBUS_MYANGLISH_ENGINE(engine);
    MyanglishActionC *action = myanglish_session_commit_and_reset(self->session);
    apply_action(self, action);
    myanglish_action_free(action);
    IBUS_ENGINE_CLASS(ibus_myanglish_engine_parent_class)->focus_out(engine);
}

static void ibus_myanglish_reset(IBusEngine *engine) {
    IBusMyanglishEngine *self = IBUS_MYANGLISH_ENGINE(engine);
    myanglish_session_reset(self->session);
    if (self->has_preedit) {
        ibus_engine_hide_preedit_text(engine);
        self->has_preedit = FALSE;
    }
    ibus_engine_hide_lookup_table(engine);
    IBUS_ENGINE_CLASS(ibus_myanglish_engine_parent_class)->reset(engine);
}

static void ibus_myanglish_candidate_clicked(
    IBusEngine *engine,
    guint index,
    guint button G_GNUC_UNUSED,
    guint state G_GNUC_UNUSED
) {
    IBusMyanglishEngine *self = IBUS_MYANGLISH_ENGINE(engine);
    MyanglishActionC *action = myanglish_session_select_candidate(self->session, index);
    apply_action(self, action);
    myanglish_action_free(action);
}

static void ibus_myanglish_property_activate(
    IBusEngine *engine,
    const gchar *prop_name,
    guint prop_state G_GNUC_UNUSED
) {
    IBusMyanglishEngine *self = IBUS_MYANGLISH_ENGINE(engine);
    if (g_strcmp0(prop_name, "myanglish-mode") == 0) {
        MyanglishActionC *action = myanglish_session_toggle_mode(self->session);
        apply_action(self, action);
        myanglish_action_free(action);
    } else if (g_strcmp0(prop_name, "myanglish-setup") == 0) {
        const gchar *setup_cmd = MYANGLISH_IBUS_SETUP_PATH;
        if (g_file_test(setup_cmd, G_FILE_TEST_IS_EXECUTABLE)) {
            gchar *argv[] = {(gchar *)setup_cmd, NULL};
            g_spawn_async(NULL, argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL);
        }
    }
}

static void ibus_myanglish_finalize(GObject *obj) {
    IBusMyanglishEngine *self = IBUS_MYANGLISH_ENGINE(obj);
    if (self->session) {
        myanglish_session_free(self->session);
        self->session = NULL;
    }
    g_clear_object(&self->table);
    g_clear_object(&self->prop_list);
    G_OBJECT_CLASS(ibus_myanglish_engine_parent_class)->finalize(obj);
}

static void ibus_myanglish_engine_class_init(IBusMyanglishEngineClass *klass) {
    GObjectClass *gobject_class = G_OBJECT_CLASS(klass);
    IBusObjectClass *ibus_object_class = IBUS_OBJECT_CLASS(klass);
    IBusEngineClass *engine_class = IBUS_ENGINE_CLASS(klass);

    gobject_class->finalize = ibus_myanglish_finalize;
    (void)ibus_object_class;

    engine_class->process_key_event = ibus_myanglish_process_key_event;
    engine_class->focus_in = ibus_myanglish_focus_in;
    engine_class->focus_out = ibus_myanglish_focus_out;
    engine_class->reset = ibus_myanglish_reset;
    engine_class->candidate_clicked = ibus_myanglish_candidate_clicked;
    engine_class->property_activate = ibus_myanglish_property_activate;
}

static void ibus_myanglish_engine_init(IBusMyanglishEngine *self) {
    gchar *dir = get_storage_dir();
    self->session = myanglish_session_new(dir);
    g_free(dir);

    self->has_preedit = FALSE;
    self->table = g_object_ref_sink(ibus_lookup_table_new(6, 0, TRUE, TRUE));
    ibus_lookup_table_set_orientation(self->table, IBUS_ORIENTATION_VERTICAL);

    self->prop_list = g_object_ref_sink(ibus_prop_list_new());

    self->mode_prop = ibus_property_new(
        "myanglish-mode",
        PROP_TYPE_NORMAL,
        ibus_text_new_from_string("MY (Myanglish)"),
        NULL,
        ibus_text_new_from_string("Toggle Myanglish / English mode"),
        TRUE,
        TRUE,
        PROP_STATE_UNCHECKED,
        NULL
    );
    ibus_property_set_symbol(self->mode_prop, ibus_text_new_from_string("MY"));
    ibus_prop_list_append(self->prop_list, self->mode_prop);

    IBusProperty *setup_prop = ibus_property_new(
        "myanglish-setup",
        PROP_TYPE_NORMAL,
        ibus_text_new_from_string("Preferences…"),
        "preferences-system",
        ibus_text_new_from_string("Open Myanglish Keyboard preferences"),
        TRUE,
        TRUE,
        PROP_STATE_UNCHECKED,
        NULL
    );
    ibus_prop_list_append(self->prop_list, setup_prop);
}
