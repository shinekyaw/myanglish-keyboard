#include "myanglish_fcitx5.h"

#include <fcitx-utils/keysym.h>
#include <fcitx-utils/standardpath.h>
#include <fcitx-utils/utf8.h>
#include <fcitx/candidatelist.h>
#include <fcitx/inputpanel.h>
#include <fcitx/statusarea.h>
#include <fcitx/text.h>
#include <fcitx/userinterfacemanager.h>

#include <cstdlib>
#include <cstring>
#include <filesystem>

namespace fcitx {

namespace {

class MyanglishCandidateWord final : public CandidateWord {
public:
    MyanglishCandidateWord(MyanglishState *state, uint32_t index, const std::string &text)
        : CandidateWord(Text(text)), state_(state), index_(index) {}

    void select(InputContext * /*inputContext*/) const override {
        if (!state_ || !state_->session()) {
            return;
        }
        MyanglishActionC *action = myanglish_session_select_candidate(state_->session(), index_);
        state_->applyAction(action);
        myanglish_action_free(action);
    }

private:
    MyanglishState *state_;
    uint32_t index_;
};

int32_t mapShortcut(FcitxShortcutMode mode) {
    switch (mode) {
    case FcitxShortcutMode::ShiftTap:
        return MYANGLISH_SHORTCUT_SHIFT_TAP;
    case FcitxShortcutMode::CtrlShiftSpace:
        return MYANGLISH_SHORTCUT_CTRL_SHIFT_SPACE;
    case FcitxShortcutMode::CapsLockTap:
        return MYANGLISH_SHORTCUT_CAPS_LOCK_TAP;
    case FcitxShortcutMode::None:
        return MYANGLISH_SHORTCUT_NONE;
    }
    return MYANGLISH_SHORTCUT_SHIFT_TAP;
}

} // namespace

MyanglishState::MyanglishState(MyanglishEngine *engine, InputContext *ic)
    : engine_(engine), ic_(ic) {
    session_ = myanglish_session_new(engine_->storageDir().c_str());
    syncConfig();
}

MyanglishState::~MyanglishState() {
    if (session_) {
        myanglish_session_free(session_);
        session_ = nullptr;
    }
}

void MyanglishState::syncConfig() {
    if (!session_) {
        return;
    }
    const auto &c = engine_->config();
    MyanglishConfigC cfg{};
    cfg.max_candidates = static_cast<uint32_t>(*c.maxCandidates);
    cfg.smart_join = *c.smartJoin;
    cfg.smart_undo_commit = *c.smartUndoCommit;
    cfg.myanmar_punctuation = *c.myanmarPunctuation;
    cfg.toggle_shortcut = mapShortcut(*c.toggleShortcut);
    cfg.font_size = 15;
    myanglish_session_update_config(session_, cfg);
}

void MyanglishState::applyAction(MyanglishActionC *action) {
    if (!action || !ic_) {
        return;
    }

    if (action->delete_before_cursor_chars > 0 &&
        ic_->capabilityFlags().test(CapabilityFlag::SurroundingText)) {
        ic_->deleteSurroundingText(-static_cast<int>(action->delete_before_cursor_chars),
                                   action->delete_before_cursor_chars);
    }

    if (action->commit_text && action->commit_text[0] != '\0') {
        ic_->commitString(action->commit_text);
    }

    ic_->inputPanel().reset();

    if (action->preedit_text && action->preedit_text[0] != '\0') {
        Text preedit(action->preedit_text, TextFormatFlag::Underline);
        preedit.setCursor(static_cast<int>(std::strlen(action->preedit_text)));
        if (ic_->capabilityFlags().test(CapabilityFlag::Preedit)) {
            ic_->inputPanel().setClientPreedit(preedit);
        } else {
            ic_->inputPanel().setPreedit(preedit);
        }
        hasPreedit_ = true;

        if (action->candidate_count > 0) {
            auto candList = std::make_unique<CommonCandidateList>();
            candList->setPageSize(static_cast<int>(*engine_->config().maxCandidates));
            candList->setLayoutHint(CandidateLayoutHint::Vertical);
            for (uint32_t i = 0; i < action->candidate_count; ++i) {
                candList->append<MyanglishCandidateWord>(
                    this, i, action->candidates[i].text ? action->candidates[i].text : "");
            }
            if (action->highlighted_index < action->candidate_count) {
                candList->setGlobalCursorIndex(static_cast<int>(action->highlighted_index));
            } else {
                candList->setGlobalCursorIndex(0);
            }
            ic_->inputPanel().setCandidateList(std::move(candList));
        }
    } else {
        hasPreedit_ = false;
    }

    ic_->updatePreedit();
    ic_->updateUserInterface(UserInterfaceComponent::InputPanel);

    if (action->mode_changed) {
        engine_->updateModeAction(ic_, action->mode);
    }
}

void MyanglishState::reset() {
    if (session_) {
        myanglish_session_reset(session_);
    }
    hasPreedit_ = false;
    if (ic_) {
        ic_->inputPanel().reset();
        ic_->updatePreedit();
        ic_->updateUserInterface(UserInterfaceComponent::InputPanel);
    }
}

void MyanglishState::commitAndReset() {
    if (!session_) {
        return;
    }
    MyanglishActionC *action = myanglish_session_commit_and_reset(session_);
    applyAction(action);
    myanglish_action_free(action);
}

MyanglishEngine::MyanglishEngine(Instance *instance)
    : instance_(instance),
      factory_([this](InputContext &ic) { return new MyanglishState(this, &ic); }) {
    instance_->inputContextManager().registerProperty("myanglishState", &factory_);

    modeAction_.setShortText("MY");
    modeAction_.setLongText("Myanglish Mode (MY)");
    modeActionConn_ = modeAction_.connect<SimpleAction::Activated>([this](InputContext *ic) {
        auto *state = ic->propertyFor(&factory_);
        if (!state || !state->session()) {
            return;
        }
        MyanglishActionC *action = myanglish_session_toggle_mode(state->session());
        state->applyAction(action);
        myanglish_action_free(action);
    });
    instance_->userInterfaceManager().registerAction("myanglish-mode", &modeAction_);
    reloadConfig();
}

std::string MyanglishEngine::storageDir() const {
    const char *xdg = std::getenv("XDG_DATA_HOME");
    std::filesystem::path base = (xdg && xdg[0] != '\0')
        ? std::filesystem::path(xdg)
        : (std::filesystem::path(std::getenv("HOME") ? std::getenv("HOME") : "/tmp") / ".local" / "share");
    auto dir = base / "myanglish";
    std::error_code ec;
    std::filesystem::create_directories(dir, ec);
    return dir.string();
}

void MyanglishEngine::updateModeAction(InputContext *ic, int32_t mode) {
    if (mode == MYANGLISH_MODE_ENGLISH) {
        modeAction_.setShortText("EN");
        modeAction_.setLongText("English Pass-Through (EN)");
    } else {
        modeAction_.setShortText("MY");
        modeAction_.setLongText("Myanglish Mode (MY)");
    }
    modeAction_.update(ic);
}

void MyanglishEngine::setConfig(const RawConfig &config) {
    config_.load(config, true);
    safeSaveAsIni(config_, "conf/myanglish.conf");
    instance_->inputContextManager().foreach([this](InputContext *ic) {
        if (auto *state = ic->propertyFor(&factory_)) {
            state->syncConfig();
        }
        return true;
    });
}

void MyanglishEngine::reloadConfig() {
    readAsIni(config_, "conf/myanglish.conf");
    instance_->inputContextManager().foreach([this](InputContext *ic) {
        if (auto *state = ic->propertyFor(&factory_)) {
            state->syncConfig();
        }
        return true;
    });
}

void MyanglishEngine::activate(const InputMethodEntry & /*entry*/, InputContextEvent &event) {
    auto *ic = event.inputContext();
    auto *state = ic->propertyFor(&factory_);
    state->syncConfig();
    ic->statusArea().addAction(StatusGroup::InputMethod, &modeAction_);
    updateModeAction(ic, myanglish_session_mode(state->session()));
}

void MyanglishEngine::deactivate(const InputMethodEntry & /*entry*/, InputContextEvent &event) {
    auto *ic = event.inputContext();
    auto *state = ic->propertyFor(&factory_);
    state->commitAndReset();
}

void MyanglishEngine::reset(const InputMethodEntry & /*entry*/, InputContextEvent &event) {
    auto *ic = event.inputContext();
    auto *state = ic->propertyFor(&factory_);
    state->reset();
}

void MyanglishEngine::keyEvent(const InputMethodEntry & /*entry*/, KeyEvent &keyEvent) {
    auto *ic = keyEvent.inputContext();
    auto *state = ic->propertyFor(&factory_);
    if (!state || !state->session()) {
        return;
    }

    const auto key = keyEvent.rawKey();
    const auto sym = key.sym();
    const bool shift = key.states().test(KeyState::Shift);
    const bool ctrl = key.states().test(KeyState::Ctrl);
    const bool alt = key.states().test(KeyState::Alt);
    const bool meta = key.states().test(KeyState::Super);
    const bool otherMods = ctrl || alt || meta;

    if (sym == FcitxKey_Shift_L || sym == FcitxKey_Shift_R) {
        MyanglishActionC *action = myanglish_session_handle_modifier(
            state->session(), !keyEvent.isRelease(), otherMods, false);
        state->applyAction(action);
        myanglish_action_free(action);
        return;
    }

    if (sym == FcitxKey_Caps_Lock && !keyEvent.isRelease()) {
        MyanglishActionC *action = myanglish_session_handle_modifier(
            state->session(), shift, otherMods, true);
        bool handled = action && action->handled;
        state->applyAction(action);
        myanglish_action_free(action);
        if (handled) {
            keyEvent.filterAndAccept();
        }
        return;
    }

    if (keyEvent.isRelease()) {
        return;
    }

    int32_t mappedKey = MYANGLISH_KEY_CHAR;
    std::string utf8Char;

    switch (sym) {
    case FcitxKey_space:
    case FcitxKey_KP_Space:
        mappedKey = MYANGLISH_KEY_SPACE;
        break;
    case FcitxKey_Return:
    case FcitxKey_KP_Enter:
    case FcitxKey_ISO_Enter:
        mappedKey = MYANGLISH_KEY_ENTER;
        break;
    case FcitxKey_BackSpace:
        mappedKey = MYANGLISH_KEY_BACKSPACE;
        break;
    case FcitxKey_Escape:
        mappedKey = MYANGLISH_KEY_ESCAPE;
        break;
    case FcitxKey_Up:
    case FcitxKey_KP_Up:
        mappedKey = MYANGLISH_KEY_ARROW_UP;
        break;
    case FcitxKey_Down:
    case FcitxKey_KP_Down:
        mappedKey = MYANGLISH_KEY_ARROW_DOWN;
        break;
    case FcitxKey_Left:
    case FcitxKey_KP_Left:
        mappedKey = MYANGLISH_KEY_ARROW_LEFT;
        break;
    case FcitxKey_Right:
    case FcitxKey_KP_Right:
        mappedKey = MYANGLISH_KEY_ARROW_RIGHT;
        break;
    case FcitxKey_Tab:
    case FcitxKey_ISO_Left_Tab:
        mappedKey = MYANGLISH_KEY_TAB;
        break;
    default: {
        uint32_t ucs4 = Key::keySymToUnicode(sym);
        if (ucs4 < 0x20 || ucs4 == 0x7f) {
            return;
        }
        utf8Char = utf8::UCS4ToUTF8(ucs4);
        break;
    }
    }

    std::string beforeText;
    const char *beforePtr = nullptr;
    if (mappedKey == MYANGLISH_KEY_BACKSPACE &&
        !state->hasPreedit() &&
        ic->capabilityFlags().test(CapabilityFlag::SurroundingText) &&
        ic->surroundingText().isValid()) {
        const std::string &full = ic->surroundingText().text();
        unsigned int cursor = ic->surroundingText().cursor();
        size_t len = utf8::lengthValidated(full);
        if (len != utf8::INVALID_LENGTH && cursor <= len && cursor > 0) {
            size_t startChar = cursor > 32 ? cursor - 32 : 0;
            auto startIt = utf8::nextNChar(full.begin(), startChar);
            auto endIt = utf8::nextNChar(full.begin(), cursor);
            beforeText.assign(startIt, endIt);
            beforePtr = beforeText.c_str();
        }
    }

    MyanglishActionC *action = myanglish_session_handle_key(
        state->session(),
        mappedKey,
        utf8Char.empty() ? nullptr : utf8Char.c_str(),
        shift,
        ctrl,
        alt,
        meta,
        beforePtr);

    bool handled = action && action->handled;
    state->applyAction(action);
    myanglish_action_free(action);
    if (handled) {
        keyEvent.filterAndAccept();
    }
}

} // namespace fcitx

FCITX_ADDON_FACTORY(fcitx::MyanglishEngineFactory);
