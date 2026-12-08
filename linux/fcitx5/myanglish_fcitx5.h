#ifndef MYANGLISH_FCITX5_H
#define MYANGLISH_FCITX5_H

#include "myanglish_desktop.h"

#include <fcitx-config/configuration.h>
#include <fcitx-config/enum.h>
#include <fcitx-config/iniparser.h>
#include <fcitx-utils/i18n.h>
#include <fcitx-utils/signals.h>
#include <fcitx/action.h>
#include <fcitx/addonfactory.h>
#include <fcitx/addonmanager.h>
#include <fcitx/inputcontext.h>
#include <fcitx/inputcontextproperty.h>
#include <fcitx/inputmethodengine.h>
#include <fcitx/instance.h>

#include <memory>

namespace fcitx {

enum class FcitxShortcutMode {
    ShiftTap,
    CtrlShiftSpace,
    CapsLockTap,
    None,
};

FCITX_CONFIG_ENUM_NAME_WITH_I18N(FcitxShortcutMode, "Shift Tap", "Ctrl+Shift+Space", "Caps Lock Tap", "None");

FCITX_CONFIGURATION(
    MyanglishFcitxConfig,
    OptionWithAnnotation<FcitxShortcutMode, FcitxShortcutModeI18NAnnotation> toggleShortcut{
        this, "ToggleShortcut", "Mode Toggle Shortcut", FcitxShortcutMode::ShiftTap};
    Option<int, IntConstrain> maxCandidates{
        this, "MaxCandidates", "Max Candidates", 6, IntConstrain(3, 9)};
    Option<bool> smartJoin{
        this, "SmartJoin", "Smart Join (Space commits Myanmar without trailing space)", true};
    Option<bool> smartUndoCommit{
        this, "SmartUndoCommit", "Smart Undo-Commit (Backspace reverts committed word)", true};
    Option<bool> myanmarPunctuation{
        this, "MyanmarPunctuation", "Map '.' and ',' to Myanmar '။' and '၊'", false};
);

class MyanglishEngine;

class MyanglishState : public InputContextProperty {
public:
    MyanglishState(MyanglishEngine *engine, InputContext *ic);
    ~MyanglishState() override;

    MyanglishDesktopSession *session() const { return session_; }
    bool hasPreedit() const { return hasPreedit_; }
    void syncConfig();
    void applyAction(MyanglishActionC *action);
    void reset();
    void commitAndReset();

private:
    MyanglishEngine *engine_;
    InputContext *ic_;
    MyanglishDesktopSession *session_ = nullptr;
    bool hasPreedit_ = false;
};

class MyanglishEngine final : public InputMethodEngineV2 {
public:
    explicit MyanglishEngine(Instance *instance);

    const Configuration *getConfig() const override { return &config_; }
    void setConfig(const RawConfig &config) override;
    void reloadConfig() override;

    void activate(const InputMethodEntry &entry, InputContextEvent &event) override;
    void deactivate(const InputMethodEntry &entry, InputContextEvent &event) override;
    void keyEvent(const InputMethodEntry &entry, KeyEvent &keyEvent) override;
    void reset(const InputMethodEntry &entry, InputContextEvent &event) override;

    Instance *instance() const { return instance_; }
    const MyanglishFcitxConfig &config() const { return config_; }
    std::string storageDir() const;
    void updateModeAction(InputContext *ic, int32_t mode);

private:
    Instance *instance_;
    MyanglishFcitxConfig config_;
    FactoryFor<MyanglishState> factory_;
    SimpleAction modeAction_;
    ScopedConnection modeActionConn_;
};

class MyanglishEngineFactory final : public AddonFactory {
public:
    AddonInstance *create(AddonManager *manager) override {
        return new MyanglishEngine(manager->instance());
    }
};

} // namespace fcitx

#endif /* MYANGLISH_FCITX5_H */
