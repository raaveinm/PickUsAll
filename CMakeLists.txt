cmake_minimum_required(VERSION 3.22)
project(Picasso LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 17)
find_package(Qt6 6.5 REQUIRED COMPONENTS Quick Concurrent)
qt_standard_project_setup(REQUIRES 6.5)
enable_testing()

if(NOT CMAKE_BUILD_TYPE MATCHES "^(Debug|Release)$")
    message(FATAL_ERROR "Use a single-config Debug or Release preset")
endif()
set(wrapper "${PROJECT_SOURCE_DIR}/gradlew")
if(APPLE AND CMAKE_SYSTEM_PROCESSOR STREQUAL "arm64")
    set(platform MacosArm64)
elseif(CMAKE_SYSTEM_NAME STREQUAL "Linux" AND CMAKE_SYSTEM_PROCESSOR MATCHES "^(x86_64|amd64)$")
    set(platform LinuxX64)
elseif(MINGW AND CMAKE_SYSTEM_PROCESSOR MATCHES "^(AMD64|amd64|x86_64)$")
    set(platform MingwX64)
    set(wrapper "${wrapper}.bat")
else()
    message(FATAL_ERROR "Expected native macOS arm64, Linux x64 or Windows MinGW x64")
endif()

function(lower_first input output)
    string(SUBSTRING "${input}" 0 1 first)
    string(TOLOWER "${first}" first)
    string(SUBSTRING "${input}" 1 -1 rest)
    set(${output} "${first}${rest}" PARENT_SCOPE)
endfunction()
lower_first("${platform}" targetDir)
lower_first("${CMAKE_BUILD_TYPE}" configDir)
set(outputDir "${PROJECT_SOURCE_DIR}/bridge/native/build/bin/${targetDir}/${configDir}Shared")
set(base "${CMAKE_SHARED_LIBRARY_PREFIX}picasso")
if(WIN32)
    set(base picasso)
endif()
set(library "${outputDir}/${base}${CMAKE_SHARED_LIBRARY_SUFFIX}")
set(header "${outputDir}/${base}_api.h")
file(GLOB_RECURSE kotlinSources CONFIGURE_DEPENDS
    "bridge/native/src/*.kt" "core/profile/src/commonMain/*.kt"
    "core/database/src/commonMain/*.kt" "core/database/src/desktopNativeMain/*.kt"
    "core/messaging/src/commonMain/*.kt" "core/model/src/commonMain/*.kt" "core/steam/src/commonMain/*.kt")
add_custom_command(OUTPUT "${library}" "${header}"
    COMMAND "${wrapper}" ":bridge:native:link${CMAKE_BUILD_TYPE}Shared${platform}"
    WORKING_DIRECTORY "${PROJECT_SOURCE_DIR}"
    DEPENDS ${kotlinSources} "${wrapper}" gradle/wrapper/gradle-wrapper.properties
        gradle/libs.versions.toml gradle.properties settings.gradle.kts build.gradle.kts
        bridge/native/build.gradle.kts core/profile/build.gradle.kts
        core/database/build.gradle.kts core/messaging/build.gradle.kts core/model/build.gradle.kts core/steam/build.gradle.kts
    VERBATIM)
add_custom_target(nativeCore DEPENDS "${library}" "${header}")
add_library(picassoCore UNKNOWN IMPORTED)
set_target_properties(picassoCore PROPERTIES IMPORTED_LOCATION "${library}")
add_dependencies(picassoCore nativeCore)
target_include_directories(picassoCore INTERFACE "${outputDir}")
file(MAKE_DIRECTORY "${outputDir}")

add_executable(abiTest bridge/native/abi_test.cpp)
target_link_libraries(abiTest PRIVATE picassoCore)
add_test(NAME abi COMMAND abiTest)

add_library(picassoQt STATIC bridge/qt/ProfileController.h bridge/qt/SteamLibrary.cpp bridge/qt/SteamController.cpp bridge/qt/MessagingController.cpp)
if(APPLE)
    target_link_libraries(picassoQt PRIVATE "-framework Security" "-framework CoreFoundation")
endif()
target_include_directories(picassoQt PUBLIC bridge/qt)
target_link_libraries(picassoQt PUBLIC Qt6::Core Qt6::Gui Qt6::Concurrent picassoCore)
target_compile_definitions(picassoQt PRIVATE PICASSO_PROPERTIES="${PROJECT_SOURCE_DIR}/local.properties")

qt_add_executable(picassoDesktop apps/desktopApp/main.cpp)
file(GLOB desktopUi CONFIGURE_DEPENDS "apps/desktopApp/*.qml" "apps/desktopApp/*.js")
qt_add_resources(picassoDesktop shell PREFIX "/" BASE apps/desktopApp FILES ${desktopUi})
target_link_libraries(picassoDesktop PRIVATE picassoQt Qt6::Quick)

add_executable(qmlTest bridge/qt/qml_test.cpp)
target_link_libraries(qmlTest PRIVATE picassoQt Qt6::Qml)
add_test(NAME qml COMMAND qmlTest)
if(WIN32)
    add_custom_command(TARGET nativeCore POST_BUILD
        COMMAND ${CMAKE_COMMAND} -E copy_if_different "${library}" "${CMAKE_BINARY_DIR}")
endif()
