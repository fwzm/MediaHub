package com.mediahub.core.trakt

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Trakt 请求频率限制（条目 142）。
 *
 * 两道闸：
 * 1) 主动限速：两次请求之间至少间隔 [minIntervalMs]；
 * 2) 被动冷却：收到 429 后按 `Retry-After` 暂停后续请求。
 *
 * 时钟与 sleep 均可注入，测试用虚拟时间验证，不真实等待。
 * 内部用 [Mutex] 串行化"检查+占位"，避免并发请求同时通过限速。
 */
class TraktRateLimiter(
    private val minIntervalMs: Long = 350L,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val mutex = Mutex()

    @Volatile
    private var nextAllowedAtMs = 0L

    @Volatile
    private var cooldownUntilMs = 0L

    /**
     * 在发起请求前调用；必要时挂起等待。
     *
     * 检查与占位在同一把锁内完成；等待结束后重新检查，
     * 这样睡眠期间新增的 429 冷却不会被绕过。
     */
    suspend fun acquire() {
        while (true) {
            val waitMs = mutex.withLock {
                val wait = maxOf(nextAllowedAtMs, cooldownUntilMs) - nowMs()
                if (wait <= 0) {
                    nextAllowedAtMs = nowMs() + minIntervalMs
                    0L
                } else {
                    wait
                }
            }
            if (waitMs <= 0) return
            sleep(waitMs)
        }
    }

    /** 在收到响应后调用；429 时按 Retry-After 进入冷却。 */
    suspend fun onResponse(code: Int, retryAfterSeconds: Long?) {
        if (code != HTTP_TOO_MANY_REQUESTS) return
        val waitSeconds = (retryAfterSeconds ?: DEFAULT_COOLDOWN_SECONDS).coerceAtLeast(1L)
        mutex.withLock {
            cooldownUntilMs = maxOf(cooldownUntilMs, nowMs() + waitSeconds * 1_000L)
        }
    }

    fun cooldownRemainingMs(): Long = (cooldownUntilMs - nowMs()).coerceAtLeast(0L)

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val DEFAULT_COOLDOWN_SECONDS = 30L
    }
}
