# 聯想詞資料（繁體）重建

官方 predict.db（rime/librime-predict data-1.0）是簡體，外掛用「上屏的字」查表，繁體上屏會查不到，所以要轉繁體重建。

    gh release download data-1.0 -R rime/librime-predict -p predict.txt
    opencc -c s2twp.json -i predict.txt -o predict-tw.txt
    J=~/Projects/trime/app/src/main/jni
    clang++ -std=c++17 -O2 -I. -I$J/librime/src -I$J/librime/include -I$J/librime-predict/src -I/opt/homebrew/include \
      $J/librime-predict/tools/build_predict.cc $J/librime-predict/src/predict_db.cc \
      -L/opt/homebrew/opt/librime/lib -lrime -L/opt/homebrew/lib -lmarisa -o build_predict
    ./build_predict predict.db < predict-tw.txt
    adb -s <序號> push predict.db /sdcard/rime/predict.db

（build_config.h 放在 rime/ 子資料夾，-I. 要指到它的上一層；需要 brew install librime）
