#!/bin/bash
# 編手機用的 whisper-cli（兩支：一般 dotprod、新晶片 i8mm），放進 app/src/main/jniLibs/arm64-v8a。
# 用法：tools/whisper-cli-android.sh <whisper.cpp 原始碼資料夾（45acbbae）> <暫存資料夾> <NDK 28 資料夾>
# 跟原版只差一處：-ac -1 ＝照聲音長度算（秒數×50＋300，512～1500）。太緊（原本 ×50＋100）長句會一直重複。
set -e
SRC=$1; TMP=$2; NDK=$3; HERE=$(cd "$(dirname "$0")/.." && pwd)
mkdir -p "$TMP/src"
git -C "$SRC" archive HEAD | tar -x -C "$TMP/src"
cd "$TMP/src"
python3 - <<'PY'
p="examples/cli/cli.cpp"; s=open(p).read()
a="            wparams.audio_ctx        = params.audio_ctx;\n"; assert s.count(a)==1
open(p,"w").write(s.replace(a,"""            wparams.audio_ctx        = params.audio_ctx >= 0 ? params.audio_ctx
                : std::max(512, std::min(1500, (int) (pcmf32.size()/WHISPER_SAMPLE_RATE)*50 + 300));
"""))
PY
build() {
  cmake -S . -B "b-$1" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-28 -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF \
    -DGGML_CPU_ARM_ARCH="$2" -DWHISPER_BUILD_TESTS=OFF -DWHISPER_BUILD_SERVER=OFF \
    -DCMAKE_C_FLAGS="-ffile-prefix-map=$TMP=." -DCMAKE_CXX_FLAGS="-ffile-prefix-map=$TMP=."
  cmake --build "b-$1" --target whisper-cli -j 8
  "$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$HERE/app/src/main/jniLibs/arm64-v8a/$3" "b-$1/bin/whisper-cli"
}
build dot armv8.2-a+dotprod+fp16 libwhispercli.so
build i8mm armv8.6-a+dotprod+fp16+i8mm libwhispercli_i8mm.so
