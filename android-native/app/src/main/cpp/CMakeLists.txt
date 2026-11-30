cmake_minimum_required(VERSION 3.22.1)
project(fbrnnoise C)

# RNNoise v0.1.1 (https://github.com/xiph/rnnoise, BSD-3). Incluye los pesos del modelo
# en src/rnn_data.c, así que no hace falta descargar nada al compilar.
set(RNNOISE_DIR ${CMAKE_CURRENT_SOURCE_DIR}/rnnoise)

add_library(fbrnnoise SHARED
    rnnoise_jni.c
    ${RNNOISE_DIR}/src/denoise.c
    ${RNNOISE_DIR}/src/rnn.c
    ${RNNOISE_DIR}/src/rnn_data.c
    ${RNNOISE_DIR}/src/rnn_reader.c
    ${RNNOISE_DIR}/src/pitch.c
    ${RNNOISE_DIR}/src/kiss_fft.c
    ${RNNOISE_DIR}/src/celt_lpc.c
)

target_include_directories(fbrnnoise PRIVATE ${RNNOISE_DIR}/include ${RNNOISE_DIR}/src)
target_compile_options(fbrnnoise PRIVATE -O3 -fvisibility=hidden -Wno-unused-parameter)
target_link_libraries(fbrnnoise PRIVATE m)
# Páginas de 16 KB (obligatorio en Google Play para Android 15+).
target_link_options(fbrnnoise PRIVATE "-Wl,-z,max-page-size=16384")
