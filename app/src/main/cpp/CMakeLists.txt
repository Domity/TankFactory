cmake_minimum_required(VERSION 3.22.1)
project("tankfactory")

add_library(
        tankfactory
        SHARED
        mirage_tank_encoder.cpp
        lsb_tank_encoder.cpp
        lsb_tank_decoder.cpp
        prism_tank_encoder.cpp
        prism_tank_decoder.cpp
        prism_tank_renderer.cpp
        encrypt.cpp
)

find_library(jnigraphics-lib jnigraphics)

target_link_libraries(
        tankfactory
        ${jnigraphics-lib}
)

target_compile_options(tankfactory PRIVATE
        -O3
        -ffast-math
        -fomit-frame-pointer

        -fno-exceptions
        -fno-rtti
        -fno-unwind-tables
        -fno-asynchronous-unwind-tables

        -fvisibility=hidden
        -fvisibility-inlines-hidden
        -fmerge-all-constants
        -ffunction-sections
        -fdata-sections

        -fstack-protector-strong
        -flto=thin
)

target_link_options(tankfactory PRIVATE
        -Wl,--gc-sections
        -Wl,--icf=all
        -Wl,--strip-all
        -Wl,--hash-style=gnu
        -Wl,--exclude-libs,ALL
        -Wl,-z,max-page-size=16384
        -fuse-ld=lld
        -flto=thin
)
