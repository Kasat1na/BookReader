# Минимальная версия CMake
cmake_minimum_required(VERSION 3.18.1)

# Название проекта
project(djvulibre-jni)

# Путь к заголовочным файлам
include_directories(${CMAKE_SOURCE_DIR}/include)

include_directories(${CMAKE_SOURCE_DIR}/stb)

# Укажите путь к .so файлам
set(DJVU_LIB_DIR ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})

# Подключите libdjvulibre.so как импортированную библиотеку
add_library(djvulibre SHARED IMPORTED)
set_target_properties(djvulibre PROPERTIES IMPORTED_LOCATION ${DJVU_LIB_DIR}/libdjvulibre.so)

# Укажите путь к вашему C++ файлу
set(NATIVE_LIB_SRC ${CMAKE_SOURCE_DIR}/native-lib.cpp)

# Создайте вашу JNI-библиотеку
add_library(native-lib SHARED ${NATIVE_LIB_SRC})

# Свяжите с libdjvulibre и библиотекой log
target_link_libraries(native-lib djvulibre log)
