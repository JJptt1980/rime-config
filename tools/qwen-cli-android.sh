#!/bin/bash
# 編手機用的 qwen-cli（新晶片 i8mm 才夠快，只編這一支），放進 app/src/main/jniLibs/arm64-v8a。
# 用法：tools/qwen-cli-android.sh <llama.cpp 原始碼資料夾（de66854b）> <暫存資料夾> <NDK 28 資料夾>
# 第三個參數寫 host：編一支 Mac 版放在暫存資料夾，拿來先試。
set -e
SRC=$1; TMP=$2; NDK=$3; HERE=$(cd "$(dirname "$0")/.." && pwd)
mkdir -p "$TMP/src"
git -C "$SRC" archive HEAD | tar -x -C "$TMP/src"
cp "$HERE/tools/qwen-cli/qwen-cli.cpp" "$TMP/src/tools/mtmd/"
cat >> "$TMP/src/tools/mtmd/CMakeLists.txt" <<'C'
add_executable(qwen-cli qwen-cli.cpp)
target_link_libraries(qwen-cli PRIVATE llama mtmd Threads::Threads)
target_compile_features(qwen-cli PRIVATE cxx_std_17)
C
cd "$TMP/src"
COMMON=(-DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DGGML_OPENMP=OFF -DLLAMA_CURL=OFF -DLLAMA_OPENSSL=OFF -DLLAMA_BUILD_TESTS=OFF)
if [ "$NDK" = host ]; then
  cmake -S . -B b-host "${COMMON[@]}" -DGGML_METAL=OFF
  cmake --build b-host --target qwen-cli -j 6
  exit
fi
cmake -S . -B b-i8mm "${COMMON[@]}" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-28 -DGGML_NATIVE=OFF -DGGML_CPU_ARM_ARCH=armv8.6-a+dotprod+fp16+i8mm \
  -DCMAKE_C_FLAGS="-ffile-prefix-map=$TMP=." -DCMAKE_CXX_FLAGS="-ffile-prefix-map=$TMP=."
cmake --build b-i8mm --target qwen-cli -j 6
"$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$HERE/app/src/main/jniLibs/arm64-v8a/libqwencli_i8mm.so" b-i8mm/bin/qwen-cli
