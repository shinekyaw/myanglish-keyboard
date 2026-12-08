#include "engine.h"

#include <locale.h>
#include <stdlib.h>
#include <string.h>

static IBusBus *bus = NULL;
static IBusFactory *factory = NULL;

static void ibus_disconnected_cb(IBusBus *bus_obj G_GNUC_UNUSED, gpointer user_data G_GNUC_UNUSED) {
    ibus_quit();
}

static void start_component(gboolean executed_by_ibus) {
    ibus_init();
    bus = ibus_bus_new();
    g_signal_connect(bus, "disconnected", G_CALLBACK(ibus_disconnected_cb), NULL);

    factory = ibus_factory_new(ibus_bus_get_connection(bus));
    ibus_factory_add_engine(factory, "myanglish", IBUS_TYPE_MYANGLISH_ENGINE);

    if (executed_by_ibus) {
        ibus_bus_request_name(bus, "org.freedesktop.IBus.Myanglish", 0);
    } else {
        IBusComponent *component = ibus_component_new(
            "org.freedesktop.IBus.Myanglish",
            "Myanglish Keyboard",
            "1.0.0",
            "MIT",
            "Myanglish",
            "https://github.com/myanglish/myanglish-keyboard",
            "",
            "myanglish"
        );
        ibus_component_add_engine(
            component,
            ibus_engine_desc_new(
                "myanglish",
                "Myanglish",
                "Hybrid Myanglish phonetic Myanmar keyboard",
                "my",
                "MIT",
                "Myanglish",
                "myanglish",
                "us"
            )
        );
        ibus_bus_register_component(bus, component);
        g_object_unref(component);
    }

    ibus_main();
}

int main(int argc, char **argv) {
    setlocale(LC_ALL, "");
    gboolean executed_by_ibus = FALSE;
    for (int i = 1; i < argc; i++) {
        if (strcmp(argv[i], "--ibus") == 0) {
            executed_by_ibus = TRUE;
        }
    }
    start_component(executed_by_ibus);
    return 0;
}
