#ifndef MYANGLISH_IBUS_ENGINE_H
#define MYANGLISH_IBUS_ENGINE_H

#include <ibus.h>

#define IBUS_TYPE_MYANGLISH_ENGINE (ibus_myanglish_engine_get_type())

G_DECLARE_FINAL_TYPE(IBusMyanglishEngine, ibus_myanglish_engine, IBUS, MYANGLISH_ENGINE, IBusEngine)

GType ibus_myanglish_engine_get_type(void);

#endif /* MYANGLISH_IBUS_ENGINE_H */
