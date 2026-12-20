#include <jni.h>
#include <android/log.h>
#include <unistd.h>

#include <algorithm>
#include <atomic>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"
#include "ggml-backend.h"
#include "common.h"
#include "chat.h"

#define TAG "CaelisLlama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

std::mutex                g_mutex;
llama_model             * g_model   = nullptr;
llama_context           * g_ctx     = nullptr;
common_chat_templates_ptr g_tmpls;
std::vector<llama_token>  g_cached;
std::string               g_info;
std::atomic<bool>         g_stop{false};

void log_cb(ggml_log_level level, const char * text, void *) {
    int prio = level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR
             : level == GGML_LOG_LEVEL_WARN  ? ANDROID_LOG_WARN : ANDROID_LOG_DEBUG;
    __android_log_print(prio, TAG, "%s", text);
}

std::string jstr(JNIEnv * env, jstring s) {
    if (!s) return {};
    const char * c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

void free_all() {
    if (g_ctx)   { llama_free(g_ctx);         g_ctx = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }
    g_tmpls.reset();
    g_cached.clear();
    g_info.clear();
}

size_t utf8_complete_prefix(const std::string & s) {
    size_t n = s.size();
    if (n == 0) return 0;

    size_t i = n;
    int cont = 0;
    while (i > 0 && cont < 4) {
        unsigned char c = (unsigned char) s[i - 1];
        if ((c & 0xC0) == 0x80) { cont++; i--; continue; }
        int need = (c & 0x80) == 0 ? 1 : (c & 0xE0) == 0xC0 ? 2 : (c & 0xF0) == 0xE0 ? 3 : (c & 0xF8) == 0xF0 ? 4 : 1;
        return (cont + 1 >= need) ? n : i - 1;
    }
    return n;
}

bool eval_range(const std::vector<llama_token> & toks, size_t from, size_t to) {
    const int32_t n_batch = (int32_t) llama_n_batch(g_ctx);
    common_batch batch(g_ctx);
    for (size_t i = from; i < to; i += n_batch) {
        const size_t end = std::min(to, i + n_batch);
        batch.clear();
        for (size_t j = i; j < end; ++j) {
            batch.add(toks[j], (llama_pos) j, 0, j == to - 1);
        }
        if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) {
            LOGE("llama_process failed at %zu", i);
            return false;
        }
        if (g_stop.load()) return false;
    }
    return true;
}

std::string build_prompt(const std::vector<common_chat_msg> & msgs) {
    common_chat_templates_inputs in;
    in.messages = msgs;
    in.add_generation_prompt = true;
    in.enable_thinking = false;
    try {
        in.use_jinja = true;
        return common_chat_templates_apply(g_tmpls.get(), in).prompt.str();
    } catch (const std::exception & e) {
        LOGE("jinja template failed (%s), falling back to legacy templates", e.what());
    }
    try {
        in.use_jinja = false;
        return common_chat_templates_apply(g_tmpls.get(), in).prompt.str();
    } catch (const std::exception & e) {
        LOGE("legacy template failed (%s), using plain prompt", e.what());
    }
    std::string p;
    for (auto & m : msgs) p += m.role + ": " + m.content + "\n";
    return p + "assistant: ";
}

}

extern "C" {

JNIEXPORT void JNICALL
Java_com_caelis_app_llama_LlamaBridge_nativeInit(JNIEnv * env, jobject, jstring jlibdir) {
    llama_log_set(log_cb, nullptr);
    std::string dir = jstr(env, jlibdir);
    LOGI("loading ggml backends from %s", dir.c_str());
    ggml_backend_load_all_from_path(dir.c_str());
    llama_backend_init();
}

JNIEXPORT jstring JNICALL
Java_com_caelis_app_llama_LlamaBridge_nativeLoad(JNIEnv * env, jobject, jstring jpath, jint n_ctx, jint n_threads) {
    std::lock_guard<std::mutex> lock(g_mutex);
    free_all();
    std::string path = jstr(env, jpath);

    llama_model_params mp = llama_model_default_params();
    g_model = llama_model_load_from_file(path.c_str(), mp);
    if (!g_model) return env->NewStringUTF("Could not load model file (is it a valid .gguf?)");

    int threads = n_threads > 0 ? n_threads
                : std::max(2, std::min(8, (int) sysconf(_SC_NPROCESSORS_ONLN) - 2));
    llama_context_params cp = llama_context_default_params();
    const int train_ctx = llama_model_n_ctx_train(g_model);
    cp.n_ctx           = (uint32_t) std::min<int>(n_ctx, train_ctx > 0 ? train_ctx : n_ctx);
    cp.n_batch         = 512;
    cp.n_ubatch        = 512;
    cp.n_threads       = threads;
    cp.n_threads_batch = threads;
    g_ctx = llama_init_from_model(g_model, cp);
    if (!g_ctx) { free_all(); return env->NewStringUTF("Could not create context (try a smaller context size)"); }

    g_tmpls = common_chat_templates_init(g_model, "");

    char desc[256] = {0};
    llama_model_desc(g_model, desc, sizeof(desc));
    std::string backends;
    for (size_t i = 0; i < ggml_backend_reg_count(); ++i) {
        if (!backends.empty()) backends += ",";
        backends += ggml_backend_reg_name(ggml_backend_reg_get(i));
    }
    g_info = std::string(desc) + " | ctx " + std::to_string(llama_n_ctx(g_ctx)) +
             " | " + std::to_string(threads) + " threads | " + backends;
    LOGI("loaded: %s", g_info.c_str());
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_caelis_app_llama_LlamaBridge_nativeInfo(JNIEnv * env, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    return env->NewStringUTF(g_info.c_str());
}

JNIEXPORT void JNICALL
Java_com_caelis_app_llama_LlamaBridge_nativeUnload(JNIEnv *, jobject) {
    g_stop = true;
    std::lock_guard<std::mutex> lock(g_mutex);
    free_all();
}

JNIEXPORT void JNICALL
Java_com_caelis_app_llama_LlamaBridge_nativeStop(JNIEnv *, jobject) {
    g_stop = true;
}

JNIEXPORT jstring JNICALL
Java_com_caelis_app_llama_LlamaBridge_nativeGenerate(JNIEnv * env, jobject,
        jobjectArray jroles, jobjectArray jcontents, jint max_tokens, jfloat temp, jobject callback) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_model || !g_ctx) return env->NewStringUTF("No local model loaded");
    g_stop = false;

    jclass cb_cls = env->GetObjectClass(callback);
    jmethodID on_bytes = env->GetMethodID(cb_cls, "onBytes", "([B)Z");

    std::vector<common_chat_msg> msgs;
    const jsize n = env->GetArrayLength(jroles);
    for (jsize i = 0; i < n; ++i) {
        common_chat_msg m;
        auto r = (jstring) env->GetObjectArrayElement(jroles, i);
        auto c = (jstring) env->GetObjectArrayElement(jcontents, i);
        m.role = jstr(env, r);
        m.content = jstr(env, c);
        env->DeleteLocalRef(r); env->DeleteLocalRef(c);
        msgs.push_back(std::move(m));
    }

    const std::string prompt = build_prompt(msgs);
    const llama_vocab * vocab = llama_model_get_vocab(g_model);
    std::vector<llama_token> toks = common_tokenize(vocab, prompt, true, true);

    const int n_ctx = (int) llama_n_ctx(g_ctx);
    if ((int) toks.size() + 16 >= n_ctx) return env->NewStringUTF("PROMPT_TOO_LONG");
    const int budget = std::min<int>(max_tokens, n_ctx - (int) toks.size() - 1);

    size_t keep = 0;
    while (keep < g_cached.size() && keep < toks.size() && g_cached[keep] == toks[keep]) keep++;
    if (keep == toks.size()) keep--;
    llama_memory_t mem = llama_get_memory(g_ctx);
    if (!llama_memory_seq_rm(mem, 0, (llama_pos) keep, -1)) {
        llama_memory_clear(mem, false);
        keep = 0;
    }
    g_cached.resize(keep);

    if (!eval_range(toks, keep, toks.size())) {
        llama_memory_clear(mem, false); g_cached.clear();
        return env->NewStringUTF(g_stop ? "" : "Prompt evaluation failed");
    }
    g_cached = toks;

    llama_sampler * smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.05f, 0.0f, 0.0f));
    if (temp <= 0.01f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
        llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.95f, 1));
        llama_sampler_chain_add(smpl, llama_sampler_init_min_p(0.05f, 1));
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temp));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    std::string pending;
    std::string err;
    common_batch batch(g_ctx);
    for (int i = 0; i < budget && !g_stop.load(); ++i) {
        llama_token tok = llama_sampler_sample(smpl, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, tok)) break;

        pending += common_token_to_piece(vocab, tok, false);
        size_t ready = utf8_complete_prefix(pending);
        if (ready > 0) {
            jbyteArray arr = env->NewByteArray((jsize) ready);
            env->SetByteArrayRegion(arr, 0, (jsize) ready, (const jbyte *) pending.data());
            jboolean go_on = env->CallBooleanMethod(callback, on_bytes, arr);
            env->DeleteLocalRef(arr);
            pending.erase(0, ready);
            if (!go_on) g_stop = true;
        }

        batch.clear();
        batch.add(tok, (llama_pos) g_cached.size(), 0, true);
        if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) { err = "Decode failed"; break; }
        g_cached.push_back(tok);
    }
    if (!pending.empty()) {
        jbyteArray arr = env->NewByteArray((jsize) pending.size());
        env->SetByteArrayRegion(arr, 0, (jsize) pending.size(), (const jbyte *) pending.data());
        env->CallBooleanMethod(callback, on_bytes, arr);
        env->DeleteLocalRef(arr);
    }
    llama_sampler_free(smpl);
    return env->NewStringUTF(err.c_str());
}

}
