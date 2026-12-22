// SPDX-FileCopyrightText: 2015 - 2026 Rime community
// SPDX-License-Identifier: GPL-3.0-or-later
//
// 手機語音辨識（Qwen3-ASR，llama.cpp 的 mtmd）。跟 whisper-cli 同一種用法：
//   qwen-cli <模型.gguf> <mmproj.gguf> <執行緒數>
// 先載好模型，再從標準輸入讀一段 16kHz 單聲道 16-bit wav，把文字印到標準輸出。
// 不開網路埠，聲音和文字都不落地。離開碼：0 成功、其他失敗。
#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <vector>

static void quiet(enum ggml_log_level level, const char * text, void *) {
    if (level >= GGML_LOG_LEVEL_ERROR && level != GGML_LOG_LEVEL_CONT) fputs(text, stderr);
}

static int fail(const char * why) {
    fprintf(stderr, "qwen-cli: %s\n", why);
    return 1;
}

int main(int argc, char ** argv) {
    if (argc < 4) return fail("usage: qwen-cli model.gguf mmproj.gguf threads");
    const int n_threads = std::max(1, atoi(argv[3]));

    llama_log_set(quiet, nullptr);
    mtmd_helper_log_set(quiet, nullptr);
    llama_backend_init();

    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    llama_model * model = llama_model_load_from_file(argv[1], mp);
    if (!model) return fail("model");

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = 4096; // 2 分鐘的錄音約 1500 個聲音 token
    cp.n_batch = 512;
    cp.n_threads = n_threads;
    cp.n_threads_batch = n_threads;
    llama_context * ctx = llama_init_from_model(model, cp);
    if (!ctx) return fail("context");

    mtmd_context_params ap = mtmd_context_params_default();
    ap.use_gpu = false;
    ap.print_timings = false;
    ap.n_threads = n_threads;
    ap.warmup = false;
    mtmd_context * mctx = mtmd_init_from_file(argv[2], model, ap);
    if (!mctx) return fail("mmproj");

    // 模型好了才讀聲音（鍵盤在使用者講話時就先把這支開起來）
    std::vector<unsigned char> wav;
    unsigned char buf[65536];
    for (size_t n; (n = fread(buf, 1, sizeof buf, stdin)) > 0;) wav.insert(wav.end(), buf, buf + n);
    if (wav.size() < 100) return fail("no audio");

    mtmd_bitmap * bmp = mtmd_helper_bitmap_init_from_buf(mctx, wav.data(), wav.size(), false, mtmd_helper_init_opt_default()).bitmap;
    if (!bmp) return fail("wav");

    // 照模型自己的對話格式；直接寫好 language Chinese，短句才不會被猜成別的語言（中英混講照樣出英文）
    const std::string prompt = std::string("<|im_start|>system\n<|im_end|>\n<|im_start|>user\n") + mtmd_default_marker() +
        "<|im_end|>\n<|im_start|>assistant\nlanguage Chinese<asr_text>";
    mtmd_input_text text{ prompt.c_str(), prompt.size(), false, true };
    mtmd_input_chunks * chunks = mtmd_input_chunks_init();
    const mtmd_bitmap * bmps[] = { bmp };
    if (mtmd_tokenize(mctx, chunks, &text, bmps, 1) != 0) return fail("tokenize");

    llama_pos n_past = 0;
    if (mtmd_helper_eval_chunks(mctx, ctx, chunks, 0, 0, cp.n_batch, true, &n_past) != 0) return fail("encode");

    llama_sampler * smpl = llama_sampler_init_greedy();
    const llama_vocab * vocab = llama_model_get_vocab(model);
    // 每秒頂多十來個字；聽到雜音時不會一直寫下去
    const int seconds = (int) (wav.size() / 32000);
    const int limit = std::min(32 + seconds * 14, (int) cp.n_ctx - (int) n_past - 1);
    std::string out;
    for (int i = 0; i < limit; i++) {
        llama_token tok = llama_sampler_sample(smpl, ctx, -1);
        if (llama_vocab_is_eog(vocab, tok)) break;
        char piece[256];
        const int n = llama_token_to_piece(vocab, tok, piece, sizeof piece, 0, false);
        if (n > 0) out.append(piece, n);
        llama_batch b = llama_batch_get_one(&tok, 1);
        if (llama_decode(ctx, b) != 0) return fail("decode");
    }
    printf("%s\n", out.c_str());
    fflush(stdout);
    _Exit(0); // 系統會收回記憶體，不用慢慢釋放
}
