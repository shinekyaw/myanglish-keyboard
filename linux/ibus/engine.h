#ifndef MYANGLISH_IBUS_ENGINE_H
#define MYANGLISH_IBUS_ENGINE_H

#include <ibus.h>

#define IBUS_TYPE_MYANGLISH_ENGINE (ibus_myanglish_engine_get_type())
#define IBUS_MYANGLISH_ENGINE(obj) \
    (G_TYPE_CHECK_INSTANCE_CAST((obj), IBUS_TYPE_MYANGLISH_ENGINE, IBusMyanglishEngine))
#define IBUS_MYANGLISH_ENGINE_CLASS(klass) \
    (G_TYPE_CHECK_CLASS_CAST((klass), IBUS_TYPE_MYANGLISH_ENGINE, IBusMyanglishEngineClass))
#define IBUS_IS_MYANGLISH_ENGINE(obj) \
    (G_TYPE_CHECK_INSTANCE_TYPE((obj), IBUS_TYPE_MYANGLISH_ENGINE))
#define IBUS_IS_MYANGLISH_ENGINE_CLASS(klass) \
    (G_TYPE_CHECK_CLASS_TYPE((klass), IBUS_TYPE_MYANGLISH_ENGINE))
#define IBUS_MYANGLISH_ENGINE_GET_CLASS(obj) \
    (G_TYPE_INSTANCE_GET_CLASS((obj), IBUS_TYPE_MYANGLISH_ENGINE, IBusMyanglishEngineClass))

typedef struct _IBusMyanglishEngine IBusMyanglishEngine;
typedef struct _IBusMyanglishEngineClass IBusMyanglishEngineClass;

struct _IBusMyanglishEngineClass {
    IBusEngineClass parent_class;
};

GType ibus_myanglish_engine_get_type(void);

#endif /* MYANGLISH_IBUS_ENGINE_H */
