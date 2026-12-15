package blbl.cat3399.core.util

import kotlinx.coroutines.CancellationException

/**
 * 与 [runCatching] 相同，但会把 [CancellationException] 原样抛出。
 *
 * 标准库的 runCatching 会捕获所有 Throwable，在协程里会把取消当作普通失败吞掉，
 * 导致已取消的任务继续走回退逻辑、写缓存甚至弹提示。包裹挂起调用的地方应使用本函数。
 */
inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
