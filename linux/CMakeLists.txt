cmake_minimum_required(VERSION 3.16)
project(myanglish-linux VERSION 1.0.0 LANGUAGES C CXX)

include(GNUInstallDirs)

option(BUILD_IBUS "Build IBus engine" ON)
option(BUILD_FCITX5 "Build Fcitx5 addon" ON)

set(RUST_LIB_PATH "${CMAKE_CURRENT_SOURCE_DIR}/../rust-core/target/release/libmyanglish_core.a"
    CACHE FILEPATH "Path to libmyanglish_core.a")
set(RUST_INCLUDE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../rust-core/include"
    CACHE PATH "Path to rust-core C headers")

if(NOT EXISTS "${RUST_LIB_PATH}")
    message(FATAL_ERROR "libmyanglish_core.a not found at ${RUST_LIB_PATH}. Run cargo build --release in rust-core first.")
endif()

set(ICON_SVG "${CMAKE_CURRENT_SOURCE_DIR}/../docs/brand/logo/symbol/myanglish-symbol-square.svg")
set(ICON_PNG "${CMAKE_CURRENT_SOURCE_DIR}/../docs/brand/logo/symbol/icon-192.png")
if(EXISTS "${ICON_SVG}")
    install(FILES "${ICON_SVG}"
        DESTINATION "${CMAKE_INSTALL_DATADIR}/icons/hicolor/scalable/apps"
        RENAME "myanglish.svg")
endif()
if(EXISTS "${ICON_PNG}")
    install(FILES "${ICON_PNG}"
        DESTINATION "${CMAKE_INSTALL_DATADIR}/icons/hicolor/192x192/apps"
        RENAME "myanglish.png")
endif()

if(BUILD_IBUS)
    find_package(PkgConfig REQUIRED)
    pkg_check_modules(IBUS REQUIRED IMPORTED_TARGET ibus-1.0 glib-2.0 gobject-2.0)

    set(MYANGLISH_IBUS_EXEC "${CMAKE_INSTALL_FULL_LIBEXECDIR}/ibus-engine-myanglish")
    set(MYANGLISH_IBUS_SETUP "${CMAKE_INSTALL_FULL_LIBEXECDIR}/ibus-setup-myanglish")
    set(MYANGLISH_ICON_PATH "myanglish")

    add_executable(ibus-engine-myanglish
        ibus/main.c
        ibus/engine.c
    )
    target_include_directories(ibus-engine-myanglish PRIVATE "${RUST_INCLUDE_DIR}")
    target_compile_definitions(ibus-engine-myanglish PRIVATE
        MYANGLISH_IBUS_SETUP_PATH="${MYANGLISH_IBUS_SETUP}"
    )
    target_link_libraries(ibus-engine-myanglish PRIVATE
        PkgConfig::IBUS
        "${RUST_LIB_PATH}"
        pthread
        dl
        m
    )

    configure_file(
        "${CMAKE_CURRENT_SOURCE_DIR}/ibus/myanglish.xml.in"
        "${CMAKE_CURRENT_BINARY_DIR}/myanglish.xml"
        @ONLY
    )

    install(TARGETS ibus-engine-myanglish
        RUNTIME DESTINATION "${CMAKE_INSTALL_LIBEXECDIR}")
    install(PROGRAMS "${CMAKE_CURRENT_SOURCE_DIR}/ibus/ibus-setup-myanglish"
        DESTINATION "${CMAKE_INSTALL_LIBEXECDIR}")
    install(FILES "${CMAKE_CURRENT_BINARY_DIR}/myanglish.xml"
        DESTINATION "${CMAKE_INSTALL_DATADIR}/ibus/component")
endif()

if(BUILD_FCITX5)
    find_package(Fcitx5Core REQUIRED)
    find_package(Fcitx5Config REQUIRED)
    find_package(Fcitx5Utils REQUIRED)

    add_library(myanglish-fcitx5 MODULE
        fcitx5/myanglish_fcitx5.cpp
    )
    set_target_properties(myanglish-fcitx5 PROPERTIES
        OUTPUT_NAME "myanglish"
        PREFIX "lib"
        CXX_STANDARD 17
        CXX_STANDARD_REQUIRED ON
    )
    target_include_directories(myanglish-fcitx5 PRIVATE "${RUST_INCLUDE_DIR}")
    target_link_libraries(myanglish-fcitx5 PRIVATE
        Fcitx5::Core
        Fcitx5::Config
        Fcitx5::Utils
        "${RUST_LIB_PATH}"
        pthread
        dl
        m
    )

    install(TARGETS myanglish-fcitx5
        LIBRARY DESTINATION "${CMAKE_INSTALL_LIBDIR}/fcitx5")
    install(FILES "${CMAKE_CURRENT_SOURCE_DIR}/fcitx5/myanglish-addon.conf.in"
        DESTINATION "${CMAKE_INSTALL_DATADIR}/fcitx5/addon"
        RENAME "myanglish.conf")
    install(FILES "${CMAKE_CURRENT_SOURCE_DIR}/fcitx5/myanglish.conf.in"
        DESTINATION "${CMAKE_INSTALL_DATADIR}/fcitx5/inputmethod"
        RENAME "myanglish.conf")
endif()
